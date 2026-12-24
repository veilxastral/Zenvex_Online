package com.zenvex.online.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenvex.online.game.Account
import com.zenvex.online.game.Audio
import com.zenvex.online.game.GameSession
import com.zenvex.online.game.Model3D
import com.zenvex.online.game.Skins
import com.zenvex.online.ui.Motion.bump
import com.zenvex.online.ui.Motion.screenIn
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

// =========================================================================== piksel ekran çerçevesi
/** Piksel tam ekran: koyu zemin, perçinli başlık şeridi, geri tuşu. */
@Composable
fun PxFrame(title: String, icon: String, onBack: () -> Unit, right: @Composable RowScope.() -> Unit = {}, bg: String? = null,
            content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(Color(0xFF14130F))) {
        // arka plan: sahne görseli (karartılmış) ya da ince ızgara deseni (piksel zemin)
        if (bg != null) SceneBackground(bg, null, dim = 0.62f)
        else Canvas(Modifier.fillMaxSize()) {
            val st = 24.dp.toPx()
            var x = 0f
            while (x < size.width) { drawRect(Color(0x08FFFFFF), Offset(x, 0f), Size(1f, size.height)); x += st }
            var y = 0f
            while (y < size.height) { drawRect(Color(0x08FFFFFF), Offset(0f, y), Size(size.width, 1f)); y += st }
        }
        Column(Modifier.fillMaxSize().screenIn().padding(horizontal = 14.dp, vertical = 8.dp)) {
            // başlık şeridi: soldan sağa sönen altın ışık, altta altın vurgu çizgisi; simge kendi gömük yuvasında
            Row(Modifier.fillMaxWidth().height(50.dp).pxPanel(Px.PanelDark)
                .drawBehind {
                    drawRect(Brush.horizontalGradient(listOf(Px.Clan.copy(alpha = 0.10f), Color.Transparent), 0f, size.width * 0.45f))
                    drawRect(Brush.horizontalGradient(listOf(Px.Clan.copy(alpha = 0.75f), Px.Clan.copy(alpha = 0.0f)), 0f, size.width * 0.6f),
                        Offset(2.dp.toPx(), size.height - 4.dp.toPx()), Size(size.width * 0.6f, 2.dp.toPx()))
                }
                .padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                PxIcon("back", size = 38.dp) { onBack() }
                Spacer(Modifier.width(10.dp))
                Box(Modifier.size(34.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFF15140F)).pxBevel(false)
                    .border(1.5.dp, Px.Clan.copy(alpha = 0.45f), RoundedCornerShape(3.dp)), contentAlignment = Alignment.Center) { Icon(icon, 22.dp, Px.Clan) }
                Spacer(Modifier.width(10.dp))
                PT(title, 22.sp, Px.Text, outline = true)
                Spacer(Modifier.weight(1f))
                right()
            }
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

/** Piksel eşya kutusu; bekleme süresi varsa üstten aşağı kararan perde + kalan saniye. */
@Composable
fun PxSlot(item: JSONObject?, size: Dp, selected: Boolean = false, hint: String? = null, glow: Boolean = false, modifier: Modifier = Modifier, ghost: String? = null) {
    val r = item?.optInt("rarity") ?: 0
    val col = Pal.rarity(r)
    // V10 yuva çerçeveleri: sıradan/nadir kızıl, epik mor ışıltılı, efsanevi ve sezonluk altın ışıltılı
    val frame = when { item == null || r < 2 -> "slot_common"; r == 2 -> "slot_epic"; else -> "slot_legend" }
    val old = Modifier.clip(RoundedCornerShape(3.dp))
        .background(if (item == null) Color(0xB81C1B17) else Color(0xE62A2924))
        .border(2.dp, Px.Edge, RoundedCornerShape(3.dp))
        .padding(2.dp)
        .border(1.dp, if (item == null) Color(0x14FFFFFF) else col.copy(alpha = 0.55f), RoundedCornerShape(2.dp))
    Box(
        modifier.size(size).artBehind(frame, alpha = if (item == null) 0.7f else 1f, fallback = old)
            .then(if (selected || glow) Modifier.border(2.dp, if (selected) Color.White else Px.Clan, RoundedCornerShape(3.dp)) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        if (item != null) {
            // V20: araba ve motosiklet anahtar simgesiyle değil kendi görüntüsüyle
            if (item.optString("id").startsWith("veh_")) VehicleImage(item.optString("id"), Modifier.padding(size * 0.1f).fillMaxSize())
            else SpriteImage("i/${item.optString("id")}", Modifier.padding(size * 0.15f).fillMaxSize().bump(item.optString("id") + item.optInt("count")))
            val cd = item.optDouble("cd", 0.0).toFloat()
            val max = item.optDouble("cdmax", 0.0).toFloat()
            if (cd > 0f && max > 0f) {
                val k = (cd / max).coerceIn(0f, 1f)
                Canvas(Modifier.fillMaxSize()) { drawRect(Color(0xB0000000), Offset.Zero, Size(this.size.width, this.size.height * k)) }
                PT("${cd.toInt() + 1}", (size.value * 0.3f).sp, Color.White, outline = true)
            }
            val n = item.optInt("count")
            if (n > 1) PT("$n", (size.value * 0.22f).sp, Color.White, Modifier.align(Alignment.BottomEnd).padding(end = 3.dp), outline = true)
            // dayanıklılık çubuğu: yuvanın altında, kalan cana göre yeşil → sarı → kırmızı; kırıkta kırmızı çarpı
            if (item.has("dur")) {
                val d = item.optInt("dur", 100).coerceIn(0, 100)
                Box(Modifier.align(Alignment.BottomCenter).padding(start = size * 0.12f, end = size * 0.12f, bottom = size * 0.07f)
                    .fillMaxWidth().height((size.value * 0.07f).coerceAtLeast(3f).dp).background(Color(0xCC000000))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(d / 100f).background(durColor(d)))
                }
                if (d == 0) Icon("close", size * 0.42f, Color(0xDDFF4A3A))
            }
        } else if (ghost != null) {
            // boş ekipman yuvası: soluk piksel siluet + küçük ad
            // koyu siluet: eşya varmış gibi görünmesin
            ArtImage(ghost, Modifier.padding(size * 0.14f).fillMaxSize().alpha(0.55f), silhouette = true)
            if (hint != null) PT(hint, (size.value * 0.16f).sp, Color(0x80FFFFFF), Modifier.align(Alignment.BottomCenter), outline = true)
        } else if (hint != null) PT(hint, (size.value * 0.2f).sp, Color(0x55FFFFFF))
    }
}

// =========================================================================== çanta (sürükle-bırak + cepler + bölmeler + sandık)
private const val TAB = 100000
private const val CHEST = 200000
private const val EQ = 300000
private const val VEH = 400000

private class DragState {
    var from by mutableStateOf(-1)
    var item by mutableStateOf<JSONObject?>(null)
    var pos by mutableStateOf(Offset.Zero)
    val rects = HashMap<Int, Rect>()
    fun target(): Int? = rects.entries.firstOrNull { it.value.contains(pos) }?.key
}

/** Miktar seçimi: yere bırak, böl, sandığa koy, çantaya al */
internal class AmountAsk(val action: String, val slot: Int, val max: Int, val start: Int, val title: String)

@Composable
fun InventoryScreen(back: () -> Unit, inGame: Boolean = false, onBuild: ((Int) -> Unit)? = null, onCraft: (() -> Unit)? = null) {
    var tick by remember { mutableIntStateOf(0) }
    val inv = remember(tick) { GameSession.ui("inventory") }
    val hero = remember(tick / 20) { GameSession.ui("profile").optInt("character") }
    val ci = inv.optInt("chest", -1)
    val chest = remember(tick, ci) { if (ci >= 0) GameSession.ui("chest:$ci") else null }
    // bekleme süreleri akarken cepleri tazele
    LaunchedEffect(Unit) { while (true) { delay(500); tick++ } }
    BagView(inv, hero, inGame, back, { name, kv -> GameSession.cmd(name, *kv) }, onCraft = onCraft, chest = chest, onBuild = onBuild) { tick++ }
}

private val EQ_LEFT = listOf("helmet" to "Kask", "jacket" to "Ceket", "pants" to "Pantolon", "boots" to "Bot")
private val EQ_RIGHT = listOf("weapon" to "Silah", "bag" to "Çanta", "ring" to "Yüzük", "necklace" to "Kolye")
private val EQUIP_KINDS = listOf("Weapon", "Helmet", "Jacket", "Boots", "Bag", "Cloak", "Ring", "Necklace")
private val BagPanel = Color(0xB4201F1C)
private val BagPanel2 = Color(0xA82B2B26)

/**
 * Çanta görünümü (veri dışarıdan: ekran görüntüsü testinde örnek JSON ile çizilir).
 * Oyun arkada görünür (yarı saydam karartma). Solda ekipman (yakında sandık varsa sandık), cepler, bölme ızgarası,
 * kenarda 4 bölme sekmesi, sağda seçili eşyanın ayrıntısı ve eylemleri.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BagView(
    inv: JSONObject, hero: Int, inGame: Boolean, back: () -> Unit,
    cmd: (String, Array<Pair<String, Any>>) -> GameSession.Reply, onCraft: (() -> Unit)? = null,
    chest: JSONObject? = null, onBuild: ((Int) -> Unit)? = null, refresh: () -> Unit,
) {
    var sel by remember { mutableStateOf<Int?>(null) }
    var selEq by remember { mutableStateOf<String?>(null) }
    var selChest by remember { mutableStateOf<Int?>(null) }
    var selVeh by remember { mutableStateOf(false) }
    var page by remember { mutableIntStateOf(0) }
    var showChest by remember { mutableStateOf(true) }
    var ask by remember { mutableStateOf<AmountAsk?>(null) }
    val drag = remember { DragState() }
    val haptic = LocalHapticFeedback.current
    val slots = inv.optJSONArray("slots")
    val pockets = inv.optInt("pockets", 4)
    val pages = inv.optJSONArray("pages")
    val n = slots?.length() ?: 0
    val pg = pages?.optJSONObject(page)?.takeIf { it.optBoolean("open") } ?: pages?.optJSONObject(0)
    val pStart = pg?.optInt("start", pockets) ?: pockets
    val pLen = pg?.optInt("len", n - pockets) ?: (n - pockets)
    val ci = chest?.optInt("i", -1) ?: -1
    val chestOn = chest != null && showChest
    val chestSlots = chest?.optJSONArray("slots")
    var rootPos by remember { mutableStateOf(Offset.Zero) }
    val quiet = remember { MutableInteractionSource() }
    // öğretici: etkin rehber adımı ve işaretlenecek denetimlerin ekran konumları
    val tutR = remember { androidx.compose.runtime.mutableStateMapOf<String, Rect>() }
    val tstep = remember(inv) { Tut.step() }
    val craftHand = remember(inv) { Tut.craftWant()?.takeIf { !it.second } != null }

    fun done(r: GameSession.Reply, ok: String? = null) {
        if (!r.ok) Toaster.show(r.msg, false) else if (r.msg.isNotEmpty()) Toaster.show(r.msg) else if (ok != null) Toaster.show(ok)
        refresh()
    }

    fun drop(from: Int, to: Int?) {
        // V20 araç yuvası: araba/motosiklet yuvaya sürüklenince takılır, yuvadan çantaya sürüklenince çıkarılır
        if (from == VEH) {
            if (to == VEH) return
            val r = cmd("veh_unequip", arrayOf())
            if (!r.ok) Toaster.show(r.msg, false) else Audio.play("pickup", 0.6f, 1.2f, bus = Audio.Bus.Ui)
            selVeh = false
            return
        }
        if (to == VEH) {
            if (from >= CHEST) return
            val r = cmd("veh_equip", arrayOf("slot" to from))
            if (!r.ok) Toaster.show(r.msg, false) else { Audio.play("pickup", 0.6f, 1.2f, bus = Audio.Bus.Ui); Toaster.show(r.msg) }
            sel = null
            return
        }
        // V15: kuşanılan eşya ekipman alanının dışına (çantaya ya da boşluğa) sürüklenince çıkarılır
        if (from >= EQ) {
            if (to != null && to >= EQ) return
            val k = (EQ_LEFT + EQ_RIGHT).getOrNull(from - EQ)?.first ?: return
            val r = cmd("unequip", arrayOf("slot" to k))
            if (!r.ok) Toaster.show(r.msg, false) else Audio.play("pickup", 0.6f, 1.2f, bus = Audio.Bus.Ui)
            selEq = null
            return
        }
        if (to == null || to == from) return
        val r = when {
            from >= CHEST -> when {
                to >= EQ -> null
                to >= CHEST -> cmd("chest_move", arrayOf("chest" to ci, "from" to from - CHEST, "to" to to - CHEST))
                else -> cmd("chest_take", arrayOf("chest" to ci, "cslot" to from - CHEST))
            }
            to >= EQ -> cmd("use", arrayOf("slot" to from))
            to >= CHEST -> cmd("chest_put", arrayOf("chest" to ci, "slot" to from))
            to >= TAB -> cmd("move_page", arrayOf("from" to from, "page" to to - TAB))
            else -> cmd("move", arrayOf("from" to from, "to" to to))
        } ?: return
        if (!r.ok && r.msg.isNotEmpty()) Toaster.show(r.msg, false)
        else if (to in EQ until VEH) Audio.play("equip", bus = Audio.Bus.Ui) else Audio.play("pickup", 0.6f, 1.2f, bus = Audio.Bus.Ui)
        sel = null; selChest = null
    }

    fun dragMod(key: Int, s: JSONObject?) = Modifier
        .onGloballyPositioned { drag.rects[key] = it.boundsInRoot() }
        .then(if (s == null) Modifier else Modifier.pointerInput(key, s.optString("id"), s.optInt("count")) {
            detectDragGesturesAfterLongPress(
                onDragStart = { o ->
                    drag.from = key; drag.item = s
                    drag.pos = (drag.rects[key]?.topLeft ?: Offset.Zero) + o
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    Audio.play("click", 0.7f, 0.8f, bus = Audio.Bus.Ui)
                },
                onDrag = { ch, d -> ch.consume(); drag.pos += d },
                onDragEnd = { drop(drag.from, drag.target()); drag.from = -1; drag.item = null; refresh() },
                onDragCancel = { drag.from = -1; drag.item = null },
            )
        })

    fun slotMod(i: Int, s: JSONObject?) = dragMod(i, s).clickable(quiet, null) {
        if (s != null) { Audio.play("click", 0.6f, bus = Audio.Bus.Ui); sel = i; selEq = null; selChest = null; selVeh = false }
    }

    // kapalı bölme seçiliyse ana çantaya dön
    if (pages?.optJSONObject(page)?.optBoolean("open") == false) page = 0

    Box(Modifier.fillMaxSize().background(Color(0x59000000)).onGloballyPositioned { rootPos = it.positionInRoot() }) {
        Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp)) {
            // ---- üst şerit
            Row(Modifier.fillMaxWidth().height(48.dp).pxPanel(BagPanel).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                PxIcon("back", Modifier.tutRect(tutR, "back"), size = 36.dp) { back() }
                Spacer(Modifier.width(10.dp))
                Icon("bag", 22.dp, Px.Clan)
                Spacer(Modifier.width(6.dp))
                PT("Çanta", 20.sp, Px.Text, outline = true)
                Spacer(Modifier.width(10.dp))
                PT("${inv.optInt("used")} / ${inv.optInt("cap")}", 14.sp, Px.Sub)
                Spacer(Modifier.weight(1f))
                Icon("coin", 18.dp, Px.Clan); Spacer(Modifier.width(4.dp)); PT(fmt(inv.optInt("gold")), 15.sp, Px.Clan)
                Spacer(Modifier.width(10.dp))
                if (chest != null) {
                    PxButton(if (chestOn) "Ekipman" else "Sandık", height = 36.dp, size = 13.sp, color = Color(0xFF8A6A3A), icon = if (chestOn) "shirt" else "bag") {
                        showChest = !showChest; selChest = null
                    }
                    Spacer(Modifier.width(6.dp))
                }
                if (onCraft != null) {
                    PxButton("Üret", Modifier.tutRect(tutR, "craft"), height = 36.dp, size = 13.sp, color = Px.Blue, icon = "craft") { onCraft() }
                    Spacer(Modifier.width(6.dp))
                }
                PxButton("Sırala", height = 36.dp, size = 13.sp, color = Px.Dark, icon = "refresh") { done(cmd("sort", arrayOf("page" to page))) }
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // ---- sol: ekipman ya da sandık
                if (chestOn) {
                    PxPanel(Modifier.width(250.dp).fillMaxHeight(), color = Color(0xB82A2116), pad = 8.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PT(chest.optString("name"), 14.sp, Px.Clan)
                            Spacer(Modifier.weight(1f))
                            PT("${chest.optInt("used")} / ${chest.optInt("cap")}", 12.sp, Px.Sub)
                        }
                        Spacer(Modifier.height(4.dp))
                        FlowRow(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (k in 0 until (chestSlots?.length() ?: 0)) {
                                val s = chestSlots!!.optJSONObject(k)
                                PxSlot(s, 54.dp, selChest == k, glow = drag.item != null && drag.target() == CHEST + k,
                                    modifier = dragMod(CHEST + k, s).clickable(quiet, null) {
                                        if (s != null) { Audio.play("click", 0.6f, bus = Audio.Bus.Ui); selChest = k; sel = null; selEq = null }
                                    }.scale(if (drag.from == CHEST + k) 0.9f else 1f))
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            PxButton("Hepsini Koy", Modifier.weight(1f), color = Px.Blue, height = 34.dp, size = 11.sp) {
                                done(cmd("chest_all", arrayOf("chest" to ci, "put" to true)))
                            }
                            PxButton("Hepsini Al", Modifier.weight(1f), color = Px.Green, height = 34.dp, size = 11.sp) {
                                done(cmd("chest_all", arrayOf("chest" to ci, "put" to false)))
                            }
                        }
                        if (chest.optInt("used") == 0) {
                            Spacer(Modifier.height(4.dp))
                            PxButton("Sandığı Sök", Modifier.fillMaxWidth(), color = Px.Dark, height = 30.dp, size = 11.sp) {
                                done(cmd("pickup_chest", arrayOf("chest" to ci)))
                            }
                        }
                    }
                } else {
                    val eq = inv.optJSONObject("eq") ?: JSONObject()
                    PxPanel(Modifier.width(196.dp).fillMaxHeight(), color = BagPanel2, pad = 8.dp) {
                        PT("Ekipman", 14.sp, Px.Clan, Modifier.align(Alignment.CenterHorizontally))
                        Row(Modifier.weight(1f).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                for ((k, label) in EQ_LEFT) EqBox(eq, k, label, selEq == k, dragMod(EQ + EQ_LEFT.indexOfFirst { it.first == k }, eq.optJSONObject(k))) { selEq = k; sel = null; selChest = null }
                            }
                            Box(Modifier.width(54.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
                                // 3B karakter elindeki silahla (kuşanınca hemen değişir)
                                val bt = rememberTime()
                                val wm = Model3D.itemModel(eq.optJSONObject("weapon")?.optString("id").orEmpty())
                                Box(Modifier.fillMaxWidth().height(150.dp)) { HeroSprite(hero, 0, bt, true, actor = "bag", weapon = wm) }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                for ((k, label) in EQ_RIGHT) EqBox(eq, k, label, selEq == k, dragMod(EQ + 4 + EQ_RIGHT.indexOfFirst { it.first == k }, eq.optJSONObject(k))) { selEq = k; sel = null; selChest = null }
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            PxStat("heart", "${inv.optDouble("max_hp").toInt()}", Px.Hard)
                            PxStat("fist", "×${"%.2f".format(inv.optDouble("dmg"))}", Px.Orange)
                            PxStat("shield", "${inv.optDouble("armor").toInt()}", Px.Sub)
                        }
                    }
                }
                // ---- cepler: oyunda hızlı kullanım tuşları; altında araç yuvası (araba/motosiklet sürüklenir)
                PxPanel(Modifier.width(70.dp).fillMaxHeight(), color = BagPanel, pad = 6.dp) {
                    PT("Cepler", 12.sp, Px.Clan, Modifier.align(Alignment.CenterHorizontally))
                    Spacer(Modifier.height(3.dp))
                    for (i in 0 until pockets) {
                        val s = slots?.optJSONObject(i)
                        PxSlot(s, 48.dp, sel == i, hint = "${i + 1}", glow = drag.item != null && drag.target() == i,
                            modifier = slotMod(i, s).align(Alignment.CenterHorizontally).scale(if (drag.from == i) 0.9f else 1f))
                        Spacer(Modifier.height(3.dp))
                    }
                    Spacer(Modifier.weight(1f))
                    val veh = inv.optJSONObject("veh")?.takeIf { it.optString("id").isNotEmpty() }
                    val vehDrop = drag.item != null && drag.target() == VEH && drag.item?.optString("id")?.startsWith("veh_") == true
                    VehSlot(veh, 48.dp, selVeh, vehDrop, dragMod(VEH, veh).align(Alignment.CenterHorizontally).clickable(quiet, null) {
                        if (veh != null) { Audio.play("click", 0.6f, bus = Audio.Bus.Ui); selVeh = true; sel = null; selEq = null; selChest = null }
                        else Toaster.show("Arabanı ya da motosikletini basılı tutup buraya sürükle")
                    })
                }
                // ---- bölme ızgarası + kenarda bölme sekmeleri
                PxPanel(Modifier.weight(1f).fillMaxHeight(), color = BagPanel2, pad = 8.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PT(pg?.optString("name") ?: "Ana Çanta", 14.sp, Px.Clan)
                        Spacer(Modifier.width(8.dp))
                        PT("${pg?.optInt("used") ?: 0} / $pLen", 12.sp, Px.Sub)
                        Spacer(Modifier.weight(1f))
                        PT("Basılı Tut: Sürükle", 10.sp, Px.Sub)
                    }
                    Spacer(Modifier.height(4.dp))
                    FlowRow(Modifier.verticalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        for (i in pStart until (pStart + pLen).coerceAtMost(n)) {
                            val s = slots!!.optJSONObject(i)
                            PxSlot(s, 54.dp, sel == i, glow = drag.item != null && drag.target() == i,
                                modifier = slotMod(i, s).scale(if (drag.from == i) 0.9f else 1f))
                        }
                    }
                }
                Column(Modifier.width(52.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (p in 0 until (pages?.length() ?: 1)) {
                        val o = pages?.optJSONObject(p) ?: JSONObject().put("open", true).put("name", "Ana Çanta")
                        BagTab(p, o, p == page, drag.item != null && drag.target() == TAB + p,
                            Modifier.onGloballyPositioned { drag.rects[TAB + p] = it.boundsInRoot() }) {
                            if (o.optBoolean("open")) { page = p; sel = null; Audio.play("click", 0.6f, bus = Audio.Bus.Ui) }
                            else Toaster.show("${o.optString("need")} Kuşanınca Açılır", false)
                        }
                    }
                }
                // ---- ayrıntı ve eylemler
                PxPanel(Modifier.width(196.dp).fillMaxHeight(), color = BagPanel, pad = 8.dp) {
                    val item: JSONObject? = sel?.let { slots?.optJSONObject(it) } ?: selEq?.let { (inv.optJSONObject("eq") ?: JSONObject()).optJSONObject(it) }
                        ?: selChest?.let { chestSlots?.optJSONObject(it) } ?: if (selVeh) inv.optJSONObject("veh")?.takeIf { it.optString("id").isNotEmpty() } else null
                    if (item == null) {
                        PT("Bir Eşya Seç", 14.sp, Px.Sub, Modifier.align(Alignment.CenterHorizontally).padding(top = 20.dp))
                        Spacer(Modifier.height(8.dp))
                        PT("İksir ve ilk yardımı cebe koy: oyunda tek dokunuşla kullanılır. Eşyayı basılı tutup bölme sekmesine, sandığa ya da ekipmana sürükleyebilirsin.",
                            11.sp, Px.Sub, maxLines = 7)
                    } else {
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { PxItemDetail(item) }
                        val count = item.optInt("count", 1)
                        val kind = item.optString("kind")
                        val s = sel; val cs = selChest
                        // onarım: tezgâhta ya da Tamirci Viktor'un yanında (bedel eksik canla orantılı)
                        if (item.optInt("dur", 100) < 100 && (s != null || selEq != null)) {
                            val near = inv.optBoolean("can_repair")
                            PxButton(if (near) "Onar · ${item.optInt("repair")} Altın" else "Onar (Tezgâh/Viktor)", Modifier.fillMaxWidth().padding(bottom = 4.dp),
                                color = Color(0xFF8A6A3A), height = 34.dp, size = 12.sp, enabled = near, icon = "hammer") {
                                val r = if (s != null) cmd("repair", arrayOf("slot" to s)) else cmd("repair", arrayOf("eq" to selEq!!))
                                Toaster.show(r.msg, r.ok); refresh()
                            }
                        }
                        if (s != null) {
                            val equippable = kind in EQUIP_KINDS
                            val usable = kind == "Consumable" || item.optString("id") == "fuel"
                            val placeable = kind == "Chest" && inGame
                            val key = item.optString("id").startsWith("veh_") && inGame
                            val vehItem = item.optString("id").startsWith("veh_")
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                // V15 (R8b): tezgâh → inşa modu (yeri parmakla seç, ✓ ile kur)
                                if (kind == "Bench" && onBuild != null) PxButton("Kur", Modifier.fillMaxWidth().tutRect(tutR, "act"), icon = "hammer", height = 38.dp, size = 14.sp) {
                                    sel = null; onBuild(s)
                                }
                                if (equippable || usable || placeable || key) PxButton(when { equippable -> "Kuşan"; placeable -> "Üsse Kur"; key -> "Aracı Çağır"; else -> "Kullan" },
                                    Modifier.fillMaxWidth().tutRect(tutR, "act"), height = 38.dp, size = 14.sp) {
                                    val r = cmd("use", arrayOf("slot" to s)); Toaster.show(r.msg, r.ok); sel = null; refresh()
                                    if (r.ok && (equippable || placeable)) Audio.play("equip", bus = Audio.Bus.Ui)
                                    // V16: balta/kazma kuşanılınca elde tutmanın faydası bir kez hatırlatılır
                                    if (equippable && r.ok && isTool(item.optString("id"))) Toaster.show("Balta ve kazma yalnız elindeyken ağaca ve kayaya güçlü vurur.")
                                }
                                if (vehItem) PxButton("Araç Yuvasına Tak", Modifier.fillMaxWidth(), color = Px.Blue, height = 32.dp, size = 12.sp, icon = "check") {
                                    val r = cmd("veh_equip", arrayOf("slot" to s)); Toaster.show(r.msg, r.ok); sel = null; refresh()
                                }
                                if (usable && s >= pockets) PxButton("Cebe Koy", Modifier.fillMaxWidth().tutRect(tutR, "act"), color = Px.Blue, height = 32.dp, size = 12.sp) {
                                    val free = (0 until pockets).firstOrNull { slots!!.isNull(it) } ?: 0
                                    val r = cmd("move", arrayOf("from" to s, "to" to free)); if (!r.ok) Toaster.show(r.msg, false); sel = null; refresh()
                                }
                                if (chestOn) PxButton("Sandığa Koy", Modifier.fillMaxWidth(), color = Color(0xFF8A6A3A), height = 32.dp, size = 12.sp) {
                                    if (count > 1) ask = AmountAsk("put", s, count, count, "Sandığa Koy")
                                    else { done(cmd("chest_put", arrayOf("chest" to ci, "slot" to s))); sel = null }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (count > 1) PxButton("Böl", Modifier.weight(1f), color = Px.Dark, height = 32.dp, size = 12.sp) {
                                        ask = AmountAsk("split", s, count - 1, count / 2, "Yığını Böl")
                                    }
                                    if (inGame) PxButton("Yere Bırak", Modifier.weight(1f), color = Px.Red, height = 32.dp, size = 11.sp) {
                                        if (count > 1) ask = AmountAsk("drop", s, count, count, "Yere Bırak")
                                        else { done(cmd("drop", arrayOf("slot" to s))); sel = null }
                                    }
                                }
                            }
                        } else if (cs != null) {
                            PxButton("Çantaya Al", Modifier.fillMaxWidth(), color = Px.Green, height = 38.dp, size = 14.sp) {
                                if (count > 1) ask = AmountAsk("take", cs, count, count, "Çantaya Al")
                                else { done(cmd("chest_take", arrayOf("chest" to ci, "cslot" to cs))); selChest = null }
                            }
                        } else if (selVeh) {
                            if (inGame) PxButton("Bin", Modifier.fillMaxWidth(), color = Px.Green, height = 38.dp, size = 14.sp, icon = "check") {
                                val r = cmd("veh_ride", arrayOf()); Toaster.show(r.msg, r.ok); selVeh = false; refresh(); if (r.ok) back()
                            }
                            Spacer(Modifier.height(4.dp))
                            PxButton("Çantaya Al", Modifier.fillMaxWidth(), color = Px.Dark, height = 34.dp, size = 13.sp) {
                                val r = cmd("veh_unequip", arrayOf()); Toaster.show(r.msg, r.ok); selVeh = false; refresh()
                            }
                        } else if (selEq != null) {
                            PxButton("Çıkar", Modifier.fillMaxWidth(), color = Px.Dark, height = 38.dp, size = 14.sp) {
                                val r = cmd("unequip", arrayOf("slot" to selEq!!)); Toaster.show(r.msg, r.ok); selEq = null; refresh()
                            }
                        }
                    }
                }
            }
        }
        TutorialBagLayer(tstep, slots, pockets, n, sel, drag.item != null, tutR, drag.rects, inv, onCraft != null, craftHand)
        // sürüklenen eşyanın hayaleti
        val it = drag.item
        if (it != null) {
            val half = with(LocalDensity.current) { 30.dp.toPx() }
            PxSlot(it, 60.dp, glow = true, modifier = Modifier.offset { IntOffset((drag.pos.x - rootPos.x - half).roundToInt(), (drag.pos.y - rootPos.y - half * 1.6f).roundToInt()) }.scale(1.1f))
        }
        // miktar seçimi
        ask?.let { a ->
            AmountDialog(a, close = { ask = null }) { k ->
                val r = when (a.action) {
                    "drop" -> cmd("drop", arrayOf("slot" to a.slot, "n" to k))
                    "split" -> cmd("split", arrayOf("slot" to a.slot, "n" to k))
                    "put" -> cmd("chest_put", arrayOf("chest" to ci, "slot" to a.slot, "n" to k))
                    else -> cmd("chest_take", arrayOf("chest" to ci, "cslot" to a.slot, "n" to k))
                }
                ask = null; sel = null; selChest = null
                done(r)
            }
        }
    }
}

/** Kenardaki bölme sekmesi: açık bölmede doluluk, kapalıda kilit + gereken çanta. */
@Composable
private fun BagTab(p: Int, o: JSONObject, selected: Boolean, glow: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val open = o.optBoolean("open")
    Column(
        modifier.size(52.dp, 58.dp).clip(RoundedCornerShape(3.dp))
            .background(if (selected) Color(0xE04A3E22) else if (open) Color(0xD02B2B26) else Color(0xB0181815))
            .border(2.dp, if (glow) Px.Clan else if (selected) Px.Clan.copy(alpha = 0.7f) else Px.Edge, RoundedCornerShape(3.dp))
            .clickable(remember { MutableInteractionSource() }, null) { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        // bölme sekmesi: 4 çanta resmi (bez kese → büyük sefer çantası); kilitli bölmede soluk resim + kilit
        Box(contentAlignment = Alignment.Center) {
            ArtImage("bagtab_$p", Modifier.size(32.dp).alpha(if (open) 1f else 0.3f))
            if (!open) Icon("lock", 16.dp, Px.Sub)
        }
        PT(if (open) "${p + 1}" else "Kilitli", if (open) 12.sp else 9.sp, if (open) Px.Text else Px.Sub)
        if (open) PT("${o.optInt("used")}/${o.optInt("len")}", 9.sp, Px.Sub)
    }
}

/** Miktar penceresi: −/+ adım, kaydırıcı, hızlı seçimler (1, yarısı, tümü). */
@Composable
internal fun AmountDialog(a: AmountAsk, close: () -> Unit, ok: (Int) -> Unit) {
    var k by remember(a) { mutableIntStateOf(a.start.coerceIn(1, a.max.coerceAtLeast(1))) }
    Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable(remember { MutableInteractionSource() }, null) { close() }, contentAlignment = Alignment.Center) {
        PxPanel(Modifier.width(360.dp).clickable(remember { MutableInteractionSource() }, null) {}, color = Color(0xF0201F1C), pad = 16.dp) {
            PT(a.title, 18.sp, Px.Clan, Modifier.align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                PxIcon("minus", size = 42.dp) { if (k > 1) k-- }
                Spacer(Modifier.width(14.dp))
                PT("$k", 28.sp, Px.Text, outline = true)
                Spacer(Modifier.width(14.dp))
                PxIcon("plus", size = 42.dp) { if (k < a.max) k++ }
            }
            if (a.max > 1) {
                Spacer(Modifier.height(6.dp))
                androidx.compose.material3.Slider(
                    value = k.toFloat(), onValueChange = { k = it.roundToInt().coerceIn(1, a.max) },
                    valueRange = 1f..a.max.toFloat(), steps = (a.max - 2).coerceIn(0, 60),
                    colors = androidx.compose.material3.SliderDefaults.colors(thumbColor = Px.Clan, activeTrackColor = Px.Orange, inactiveTrackColor = Px.Dark),
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for ((label, v) in listOf("1" to 1, "Yarısı" to (a.max / 2).coerceAtLeast(1), "Tümü" to a.max))
                    PxButton(label, Modifier.weight(1f), color = if (k == v) Px.Blue else Px.Dark, height = 34.dp, size = 13.sp) { k = v }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PxButton("Vazgeç", Modifier.weight(1f), color = Px.Dark, height = 40.dp, size = 14.sp) { close() }
                PxButton("Onayla", Modifier.weight(1f), height = 40.dp, size = 14.sp) { ok(k) }
            }
        }
    }
}

@Composable
private fun EqBox(eq: JSONObject, key: String, label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val ghost = when (key) { "weapon" -> null; "necklace" -> "slot_neck"; else -> "slot_$key" }
    PxSlot(eq.optJSONObject(key), 52.dp, selected, hint = label, ghost = ghost,
        modifier = modifier.clickable(remember { MutableInteractionSource() }, null) { Audio.play("click", 0.6f, bus = Audio.Bus.Ui); onClick() })
}

@Composable
private fun PxStat(icon: String, v: String, col: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, 14.dp, col); Spacer(Modifier.width(3.dp)); PT(v, 12.sp)
    }
}

private val RARITY_NAMES = listOf("Sıradan", "Nadir", "Destansı", "Efsanevi", "Sezonluk")
private val KIND_NAMES = mapOf("Material" to "Malzeme", "Consumable" to "Tüketilebilir", "Ammo" to "Mermi", "Weapon" to "Silah", "Helmet" to "Kask",
    "Jacket" to "Ceket", "Boots" to "Bot", "Bag" to "Çanta", "Cloak" to "Pelerin", "Pants" to "Pantolon", "Chest" to "Sandık", "Currency" to "Para", "Ring" to "Yüzük", "Necklace" to "Kolye",
    "Tool" to "Alet")

/** balta ve kazma: çantada durunca da çalışan aletler */
private fun isTool(id: String) = id.startsWith("t_axe_") || id.startsWith("t_pick_")

@Composable
fun PxItemDetail(item: JSONObject) {
    val r = item.optInt("rarity")
    Row(verticalAlignment = Alignment.CenterVertically) {
        PxSlot(item, 64.dp)
        Spacer(Modifier.width(8.dp))
        Column {
            PT(item.optString("name"), 15.sp, Pal.rarity(r), maxLines = 2)
            PT("${RARITY_NAMES.getOrElse(r) { "" }} · ${KIND_NAMES[item.optString("kind")] ?: ""}", 11.sp, Px.Sub)
        }
    }
    Spacer(Modifier.height(8.dp))
    if (item.has("dur")) {
        val d = item.optInt("dur", 100)
        Row(verticalAlignment = Alignment.CenterVertically) {
            PT(if (d == 0) "Kırık · Onarılmalı" else "Dayanıklılık %$d", 13.sp, durColor(d))
        }
        PxBar(d / 100f, durColor(d), Modifier.fillMaxWidth(), 6.dp)
        Spacer(Modifier.height(6.dp))
    }
    PT(item.optString("desc"), 12.sp, Px.Text, maxLines = 6)
    if (isTool(item.optString("id"))) PT("Alet yalnız elindeyken işe yarar; çantada dururken ağaca ve kayaya yumruk gücüyle vurursun.", 11.sp, Px.Sub, maxLines = 3)
    Spacer(Modifier.height(4.dp))
    PT("Değer: ${item.optInt("value")} Altın", 11.sp, Px.Clan)
}

/** Dayanıklılık rengi: %50 üstü yeşil, %20-50 sarı, altı kırmızı */
fun durColor(d: Int): Color = when {
    d > 50 -> Color(0xFF6AD86A)
    d > 20 -> Color(0xFFFFC840)
    else -> Color(0xFFFF4A3A)
}

/** Oyun içi cep tuşu (HUD): eşya + bekleme perdesi. */
@Composable
fun PocketButton(item: JSONObject?, index: Int, onClick: () -> Unit) {
    PxSlot(item, 56.dp, hint = "${index + 1}",
        modifier = Modifier.clickable(remember { MutableInteractionSource() }, null) { onClick() })
}


private fun eqKeyFor(kind: String): Int? {
    val k = when (kind) { "Weapon" -> "weapon"; "Helmet" -> "helmet"; "Jacket" -> "jacket"; "Boots" -> "boots"; "Bag" -> "bag"; "Ring" -> "ring"; "Necklace" -> "necklace"; else -> return null }
    val l = EQ_LEFT.indexOfFirst { it.first == k }
    if (l >= 0) return EQ + l
    val r = EQ_RIGHT.indexOfFirst { it.first == k }
    return if (r >= 0) EQ + 4 + r else null
}

/** Çantadaki öğretici: hangi eşyaya dokunulacak, hangi düğmeye basılacak, eşya nereye oturacak; her aşama ayrı gösterilir */
@Composable
private fun TutorialBagLayer(
    step: String, slots: org.json.JSONArray?, pockets: Int, n: Int, sel: Int?, dragging: Boolean,
    tut: Map<String, Rect>, rects: Map<Int, Rect>, inv: JSONObject, hasCraft: Boolean, craftHand: Boolean = false,
) {
    // rehber dışı (ana görev) el üretimi: Üret düğmesi parlar
    if (step !in setOf("g4", "g4b", "g4d", "g4f", "g4c", "g4e", "g4g", "g4h", "g4i", "g5", "g5b") && craftHand && hasCraft) {
        TutLayer(listOf(TutTarget(tut["craft"], "Üret'e Bas", below = true)), "Görevin bir üretim istiyor: Üret'e bas, istenen tarif parlayacak.")
        return
    }
    if (step.isEmpty()) return
    val tg = ArrayList<TutTarget>()
    var text: String? = null
    when (step) {
        "g4", "g4b", "g4d", "g4f" -> if (hasCraft) {
            tg += TutTarget(tut["craft"], "Üret'e Bas", below = true)
            text = when (step) {
                "g4" -> "Üst şeritteki parlayan Üret düğmesine bas. Açılan ekranda Şifa sekmesinden Bandaj'ı seçip Üret'e basacaksın."
                "g4b" -> "Üret düğmesine bas; Silah Ve Alet sekmesinden Taş Balta'yı seç ve Üret'e bas. Malzemeyi sana ben verdim."
                "g4d" -> "Üret düğmesine bas; Silah Ve Alet sekmesinden Taş Kazma'yı seç ve Üret'e bas."
                else -> "Üret düğmesine bas; Silah Ve Alet sekmesinden Sopa’yı seç ve Üret'e bas."
            }
        }
        "g4c", "g4e", "g4g", "g4h", "g4i", "g5", "g5b" -> {
            val from = if (step == "g5" || step == "g5b") pockets else 0
            val idx = (from until n).firstOrNull { i ->
                val o = slots?.optJSONObject(i) ?: return@firstOrNull false
                val id = o.optString("id"); val kind = o.optString("kind")
                when (step) {
                    "g4c" -> id.startsWith("t_axe_")
                    "g4e" -> id.startsWith("t_pick_")
                    "g4g" -> id == "w_bat"
                    "g4h" -> id == "helm_basic" || id == "jacket_basic"
                    "g4i" -> kind == "Bench"
                    "g5" -> kind == "Consumable"
                    else -> id == "bandage"
                }
            }
            if (idx == null) {
                // g5b: bandaj zaten cepte; çantayı kapatıp cebe dokunması gerekir
                if (step == "g5b") {
                    tg += TutTarget(tut["back"], "Çantayı Kapat", below = true)
                    text = "Bandaj cebinde. Çantayı kapat ve ekranın altındaki parlayan cebe dokun: kullanılır, bekleme süresine girer."
                }
            } else {
                val item = slots?.optJSONObject(idx)
                val picked = sel == idx
                val pocketFree = (0 until pockets).firstOrNull { slots?.isNull(it) != false } ?: 0
                val pocket = rects[pocketFree]
                val wear = step == "g4c" || step == "g4e" || step == "g4g" || step == "g4h"
                when {
                    dragging -> if (step == "g5" || step == "g5b") {
                        tg += TutTarget(pocket, "Burada Bırak", tap = false)
                        text = "Parmağını kaldırınca eşya cebe girer. Cep boşsa parlayan yuvaya bırak."
                    }
                    !picked -> {
                        tg += TutTarget(rects[idx], if (step == "g5" || step == "g5b") "Basılı Tut" else "Dokun")
                        if (step == "g5" || step == "g5b") tg += TutTarget(pocket, "Buraya Sürükle", tap = false)
                        text = when (step) {
                            "g4c" -> "Parlayan Taş Balta'ya dokun: seçilince sağ panelde bilgisi ve Kuşan düğmesi çıkar."
                            "g4e" -> "Parlayan Taş Kazma'ya dokun ve Kuşan'a bas: kazma yalnız elindeyken kayaya güçlü vurur."
                            "g4g" -> "Parlayan Bıçağa dokun: seçilince sağ panelde bilgisi ve Kuşan düğmesi çıkar."
                            "g4h" -> "Parlayan kask ya da ceketi seç. İkisini de giyeceksin, sırayla dokun."
                            "g4i" -> "Parlayan Tezgâh'a dokun: sağ panelde Kur düğmesi çıkar."
                            else -> "Parlayan eşyaya parmağını yarım saniye basılı tut, sonra soldaki parlayan cebe sürükleyip bırak. Dokunup Cebe Koy'u seçmek de olur."
                        }
                    }
                    else -> {
                        val kind = item?.optString("kind").orEmpty()
                        when {
                            wear -> {
                                tg += TutTarget(tut["act"], "Kuşan'a Bas")
                                eqKeyFor(kind)?.let { tg += TutTarget(rects[it], "Buraya Oturur", tap = false) }
                                text = "Kuşan'a bas: eşya parlayan ekipman yuvasına oturur. Çıkarmak istersen yuvadan dışarı sürüklersin."
                            }
                            step == "g4i" -> {
                                tg += TutTarget(tut["act"], "Kur'a Bas")
                                text = "Kur'a bas, sonra yerde yeşil çıkan bir noktaya dokunup ✓ ile tezgâhı yerleştir."
                            }
                            else -> {
                                tg += TutTarget(tut["act"], "Cebe Koy'a Bas")
                                tg += TutTarget(pocket, "Buraya Girer", tap = false)
                                text = "Cebe Koy'a bas: eşya parlayan cebe girer. Sürükleyerek de koyabilirsin."
                            }
                        }
                    }
                }
            }
        }
    }
    TutLayer(tg, text)
}

/**
 * Tamirci Viktor'un atölyesi: motosiklet ve araba için gereken parçalar (elde / gereken, nereden çıktığı), parçaları ver
 * tuşu ve bekleyen üretimler (kalan süre). Araç hazır olunca anahtarı postayla gelir; anahtar kullanılınca araç yanına gelir.
 */
@Composable
fun GarageScreen(close: () -> Unit) {
    var tick by remember { mutableIntStateOf(0) }
    val data = remember(tick) { GameSession.ui("garage") }
    var orders by remember { mutableStateOf(JSONArray(com.zenvex.online.net.Supa.canned("zx_vehicle_orders") ?: "[]")) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(tick) { Account.vehicleOrders { r -> r.onSuccess { orders = it } } }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(1000) } }
    PxDialog("Tamirci Viktor · Araç Üretimi", close, 820.dp) {
        // atölye manzarası (yarım kalmış cip, lamba ışığı) ve Viktor'un notu
        SceneBackground("bg_garage", null, Modifier.fillMaxWidth().height(96.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(4.dp)),
            dim = 0.35f, zoom = 1.0f, ay = 0.62f) {
            PT("Parçaları tezgâhta üret, bana getir. Aracı hazırlarım, anahtarını postana yollarım.", 14.sp, Px.Text, maxLines = 2,
                modifier = Modifier.align(Alignment.BottomStart).padding(10.dp))
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().height(250.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (b in data.optJSONArray("builds").objs()) {
                Column(Modifier.weight(1f).fillMaxHeight().pxPanel(Px.PanelDark).padding(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ItemSlot(b.optString("key"), 0, 3, 46.dp)
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            PT(b.optString("name"), 18.sp, Px.Orange)
                            PT("Üretim: ${b.optInt("mins")} Dakika" + if (b.optBoolean("owned")) " · Anahtarın Var" else "", 11.sp, Px.Sub)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        for (p in b.optJSONArray("parts").objs()) {
                            val ok = p.optInt("have") >= p.optInt("need")
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ItemSlot(p.optString("id"), 0, 0, 34.dp)
                                Spacer(Modifier.width(6.dp))
                                Column(Modifier.weight(1f)) {
                                    PT(p.optString("name"), 13.sp, Px.Text)
                                    PT(p.optString("src"), 10.sp, Px.Sub)
                                }
                                PT("${p.optInt("have")} / ${p.optInt("need")}", 13.sp, if (ok) Px.Name else Color(0xFFFF6A5A))
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    val can = b.optBoolean("can") && data.optBoolean("near") && !busy
                    PxButton("Parçaları Ver", Modifier.fillMaxWidth(), color = Px.Green, height = 38.dp, size = 14.sp, enabled = can) {
                        val k = b.optInt("kind")
                        val r = GameSession.cmd("vehicle_order", "kind" to k)
                        if (!r.ok) { Toaster.show(r.msg, false); return@PxButton }
                        busy = true
                        Account.vehicleOrder(k) { res ->
                            busy = false
                            res.onSuccess { Toaster.show(r.msg, true); GameSession.save(cloud = true) }
                                .onFailure { e -> GameSession.cmd("vehicle_refund", "kind" to k); Toaster.show(e.message ?: "Sipariş alınamadı", false) }
                            tick++
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        PT("Üretimdekiler", 15.sp, Px.Orange)
        val list = orders.objs()
        if (list.isEmpty()) PT("Şu an üretimde araç yok.", 12.sp, Px.Sub)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (o in list.take(3)) OrderCard(o, data, now)
        }
    }
}

/** Üretimdeki araç: perçinli sipariş kartı (solda simge penceresi, ortada ad/süre, altta ilerleme çubuğu) */
@Composable
private fun OrderCard(o: org.json.JSONObject, data: org.json.JSONObject, now: Long) {
    val left = (o.optLong("ready") - now).coerceAtLeast(0L)
    val build = data.optJSONArray("builds").objs().firstOrNull { it.optString("name") == o.optString("name") }
    val total = (build?.optInt("mins") ?: 0) * 60000L
    val prog = if (total <= 0L) (if (left > 0) 0.5f else 1f) else (1f - left.toFloat() / total).coerceIn(0f, 1f)
    val w = 260.dp; val h = w / 3.1f
    Box(Modifier.size(w, h)) {
        ArtImage("card_order", Modifier.fillMaxSize())
        Box(Modifier.offset(w * 0.075f, h * 0.24f).size(w * 0.18f, h * 0.55f), contentAlignment = Alignment.Center) {
            ArtImage("tab_vehicle", Modifier.fillMaxSize().padding(3.dp))
            build?.let { ItemSlot(it.optString("key"), 0, 3, w * 0.16f) }
        }
        Column(Modifier.offset(w * 0.335f, h * 0.24f).width(w * 0.6f)) {
            PT(o.optString("name"), 14.sp, Px.Orange, maxLines = 1)
            PT(if (left > 0) "%d:%02d".format(left / 60000, left / 1000 % 60) + " kaldı" else "Hazır, postana bak", 11.sp,
                if (left > 0) Px.Text else Px.Name, maxLines = 1)
        }
        Box(Modifier.offset(w * 0.322f, h * 0.805f).size(w * 0.6f * prog, h * 0.07f).background(if (left > 0) Color(0xFFE0A040) else Color(0xFF7AE07A)))
    }
}

private val DIA = Color(0xFF7FE0FF)
private val DIA_D = Color(0xFF1E5A8A)
private val LEG = Color(0xFFFFC83A)
private val EPIC = Color(0xFFC07AFF)
private val RARE = Color(0xFF6AB8FF)

/** Sandıkta çıkabilecekler (supabase zx_crate_open ile aynı oranlar) */
private val ODDS = listOf(
    "Efsanevi Kaplama (6 Çeşit)" to "%1,5", "Destansı Kaplama (4 Çeşit)" to "%4", "Karanlık Yüzük" to "%1",
    "Titan Parçası ×2" to "%5", "Karanlık Kolye" to "%3,5", "Karanlık Kristal ×2" to "%9", "Güç İksiri ×3" to "%11",
    "Askerî Sandık" to "%11", "İlk Yardım Kiti ×5" to "%15", "Can İksiri ×3" to "%17", "1.000 Altın" to "%22",
)

private enum class Phase { Idle, Opening, Reveal }

@Composable
fun CrateScreen(back: () -> Unit) {
    var tick by remember { mutableIntStateOf(0) }
    val data = remember(tick) { GameSession.ui("skins") }
    var phase by remember { mutableStateOf(Phase.Idle) }
    var results by remember { mutableStateOf<List<String>>(emptyList()) }
    var tab by remember { mutableIntStateOf(0) }
    CrateView(data, tab, phase, results, Skins.pity, back, { tab = it },
        open = { n, price ->
            phase = Phase.Opening
            Skins.open(n, price, data.optInt("gems")) { r ->
                if (r == null) phase = Phase.Idle else { results = r; tick++ }
            }
        },
        opened = { if (results.isNotEmpty()) phase = Phase.Reveal },
        done = { phase = Phase.Idle; results = emptyList(); tick++ },
        equip = { id, kind -> val r = Skins.equip(id, kind); Toaster.show(r.msg, r.ok); tick++ })
}

@Composable
private fun CrateView(
    data: JSONObject, tab: Int, phase: Phase, results: List<String>, pity: Int, back: () -> Unit, setTab: (Int) -> Unit,
    open: (Int, Int) -> Unit, opened: () -> Unit, done: () -> Unit, equip: (String, String) -> Unit, revealAt: Float? = null,
) {
    val t = rememberTime()
    var odds by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null) {}) {
        CrateBackground(t)
        Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CloseButton(40.dp) { back() }
                Spacer(Modifier.width(12.dp))
                PT("Elmas Sandığı", 26.sp, DIA, outline = true)
                Spacer(Modifier.width(14.dp))
                CrateTab("Sandık", "gift", tab == 0) { setTab(0) }
                Spacer(Modifier.width(6.dp))
                CrateTab("Koleksiyon", "hanger", tab == 1) { setTab(1) }
                Spacer(Modifier.weight(1f))
                Icon("gem", 22.dp, DIA); Spacer(Modifier.width(5.dp)); PT(fmt(data.optInt("gems")), 20.sp, DIA)
            }
            if (tab == 0) CrateMain(data, phase, pity, t, open, opened) { odds = true }
            else Collection(data, equip)
        }
        if (phase == Phase.Reveal) RevealOverlay(results, data, t, done, revealAt)
        if (odds) PxDialog("Olasılıklar", { odds = false }, 460.dp) {
            Column(Modifier.height(260.dp).verticalScroll(rememberScrollState())) {
                PT("Her açılış bağımsızdır. 50 açılışta en az bir Efsanevi Kaplama garantidir; önce sahip olmadıkların çıkar. Sahip olduğun kaplama tekrar çıkarsa Altına dönüşür (Efsanevi 2.000, Destansı 800).",
                    12.sp, Px.Sub, maxLines = 5)
                Spacer(Modifier.height(6.dp))
                for ((n, p) in ODDS) Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    PT(n, 14.sp, if (n.startsWith("Efsanevi")) LEG else if (n.startsWith("Destansı")) EPIC else Px.Text, Modifier.weight(1f)); PT(p, 14.sp, Px.Clan)
                }
            }
        }
    }
}

/** Kasa odası: derin mavi-mor gradyan, sandığın arkasından dönen ışık huzmeleri, yükselen elmas tozu, kenar karartma */
@Composable
private fun CrateBackground(t: Float) {
    // V10 kasa odası (kürsü, zırhlı kapı, kızıl-altın çizgiler); yoksa kodla gradyan
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val vault = remember { UiArt.image(ctx, "crate_vault") } != null
    if (vault) LiveScene(SceneKind.VAULT, dim = 0.2f)
    Canvas(Modifier.fillMaxSize()) {
        if (!vault) drawRect(Brush.radialGradient(listOf(Color(0xFF2A2F6A), Color(0xFF14123A), Color(0xFF07060F)), Offset(size.width * 0.38f, size.height * 0.55f), size.width * 0.7f))
        val c = Offset(size.width * 0.38f, size.height * 0.56f)
        rotate(t * 8f, c) {
            for (i in 0 until 14) {
                val a = i * (2 * PI.toFloat() / 14)
                val p = Path().apply {
                    moveTo(c.x, c.y)
                    lineTo(c.x + cos(a - 0.07f) * size.width, c.y + sin(a - 0.07f) * size.width)
                    lineTo(c.x + cos(a + 0.07f) * size.width, c.y + sin(a + 0.07f) * size.width)
                    close()
                }
                drawPath(p, Brush.radialGradient(listOf(DIA.copy(alpha = 0.16f), Color.Transparent), c, size.width * 0.55f))
            }
        }
        // zemin: parlak kasa platformu
        drawOval(Brush.radialGradient(listOf(DIA.copy(alpha = 0.35f), Color.Transparent), Offset(c.x, size.height * 0.86f), size.width * 0.22f),
            Offset(c.x - size.width * 0.22f, size.height * 0.80f), Size(size.width * 0.44f, size.height * 0.12f))
        for (i in 0 until 46) {
            val x = ((i * 53) % 100) / 100f * size.width
            val sp = 0.03f + (i % 6) * 0.01f
            val y = size.height * (1f - ((t * sp + i * 0.21f) % 1f))
            val k = 0.3f + 0.4f * sin(t * 3f + i)
            val r = 1.5f + (i % 3)
            drawRect(DIA.copy(alpha = k), Offset(x + sin(t + i) * 8f, y), Size(r * 2, r * 2))
        }
        drawRect(Brush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f)), center, size.maxDimension * 0.75f))
    }
}

@Composable
private fun CrateTab(name: String, icon: String, on: Boolean, onClick: () -> Unit) {
    Row(Modifier.clip(RoundedCornerShape(3.dp)).background(if (on) Brush.verticalGradient(listOf(Color(0xFF2E6A9A), DIA_D)) else Brush.verticalGradient(listOf(Color(0xCC201E30), Color(0xCC14122A))))
        .border(2.dp, if (on) DIA.copy(alpha = 0.8f) else Color(0xFF34305A), RoundedCornerShape(3.dp)).clickable { onClick() }.padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, 16.dp, if (on) Color.White else Px.Sub); Spacer(Modifier.width(6.dp)); PT(name, 14.sp, if (on) Color.White else Px.Sub)
    }
}

@Composable
private fun CrateMain(data: JSONObject, phase: Phase, pity: Int, t: Float, open: (Int, Int) -> Unit, opened: () -> Unit, showOdds: () -> Unit) {
    // açılış animasyonu: sandık sallanır, kapak kalkar, ışık patlar; sunucu yanıtı gelince açılış biter
    var openT by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(phase) {
        if (phase == Phase.Opening) {
            openT = 0f
            val start = System.nanoTime()
            while (openT < 1.6f) { androidx.compose.runtime.withFrameNanos { openT = (it - start) / 1e9f } }
            opened()
        } else openT = 0f
    }
    Row(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1.1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
            DiamondCrate(t, if (phase == Phase.Opening) openT else 0f, Modifier.size(250.dp))
        }
        Column(Modifier.weight(1f).fillMaxHeight().padding(top = 16.dp, bottom = 6.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Column {
                PT("Efsanevi Kaplamalar", 18.sp, LEG)
                PT("Karakterine ve aracına özel efsanevi görünümler, sürerken ve yürürken ışık izi bırakır.", 12.sp, Px.Text, maxLines = 3)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (id in listOf("sk_gold", "sk_blood", "sk_frost", "vs_flame")) SkinPreview(id, Modifier.size(58.dp), t, small = true)
                }
                Spacer(Modifier.height(10.dp))
                // garanti sayacı
                PT("Efsanevi Garantisine: $pity Açılış", 13.sp, LEG)
                Spacer(Modifier.height(3.dp))
                Box(Modifier.width(280.dp).height(12.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFF15140F)).padding(1.dp)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(((50 - pity) / 50f).coerceIn(0f, 1f)).background(Brush.horizontalGradient(listOf(Color(0xFFB07A10), LEG))))
                }
                Spacer(Modifier.height(4.dp))
                PT("Olasılıkları Gör", 12.sp, DIA, Modifier.clickable { showOdds() })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val busy = phase != Phase.Idle
                OpenButton("1 Kez Aç", data.optInt("price", 120), null, !busy, t) { open(1, data.optInt("price", 120)) }
                OpenButton("10 Kez Aç", data.optInt("price10", 1080), "%10 İndirim", !busy, t) { open(10, data.optInt("price10", 1080)) }
            }
        }
    }
}

/**
 * Kodla çizilmiş elmas sandığı: koyu çelik gövde, altın bantlar ve perçinler, önünde parlayan kesme elmas.
 * [open] 0..1.6 sn: 0-0.9 sallanma (artan), 0.9-1.6 kapak kalkar ve içinden ışık patlar.
 */
@Composable
private fun DiamondCrate(t: Float, open: Float, modifier: Modifier) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val closed = remember { UiArt.image(ctx, "crate_closed") }
    val opened = remember { UiArt.image(ctx, "crate_open") }
    if (closed != null && opened != null) {
        // V10 çizim sandık: sallanır, kapak açılınca ışık patlar
        Canvas(modifier) {
            val w = size.width; val h = size.height
            val shake = if (open in 0.01f..0.9f) sin(open * 70f) * open * 9f else 0f
            val bob = if (open == 0f) sin(t * 2f) * 4f else 0f
            val lid = ((open - 0.9f) / 0.5f).coerceIn(0f, 1f)
            val img = if (lid > 0f) opened else closed
            val k = minOf(w / img.width, h / img.height) * 0.92f
            val iw = img.width * k; val ih = img.height * k
            val cx = w / 2 + shake; val bottom = h * 0.9f + bob
            drawOval(Color.Black.copy(alpha = 0.45f), Offset(cx - iw * 0.45f, bottom - h * 0.05f), Size(iw * 0.9f, h * 0.1f))
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFF3040).copy(alpha = 0.25f + 0.1f * sin(t * 3f)), Color.Transparent), Offset(cx, bottom - ih * 0.5f), w * 0.5f),
                w * 0.5f, Offset(cx, bottom - ih * 0.5f))
            if (lid > 0f) drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = lid), DIA.copy(alpha = 0.6f * lid), Color.Transparent),
                Offset(cx, bottom - ih * 0.6f), w * 0.7f * lid), w * 0.7f * lid, Offset(cx, bottom - ih * 0.6f))
            drawArt(img, cx - iw / 2, bottom - ih, iw, ih)
        }
        return
    }
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val shake = if (open in 0.01f..0.9f) sin(open * 70f) * open * 9f else 0f
        val bob = if (open == 0f) sin(t * 2f) * 4f else 0f
        val lid = ((open - 0.9f) / 0.5f).coerceIn(0f, 1f)
        val cx = w / 2 + shake; val top = h * 0.36f + bob
        val bw = w * 0.78f; val bh = h * 0.42f; val lx = cx - bw / 2
        // gölge
        drawOval(Color.Black.copy(alpha = 0.45f), Offset(cx - bw * 0.55f, top + bh - 4f), Size(bw * 1.1f, h * 0.1f))
        // içten gelen ışık (kapak kalkarken)
        if (lid > 0f) {
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = lid), DIA.copy(alpha = 0.7f * lid), Color.Transparent), Offset(cx, top), w * 0.7f * lid), w * 0.7f * lid, Offset(cx, top))
            for (i in 0 until 9) {
                val a = -PI.toFloat() / 2 + (i - 4) * 0.22f
                drawLine(Color.White.copy(alpha = 0.6f * lid), Offset(cx, top), Offset(cx + cos(a) * w * lid, top + sin(a) * w * lid), 6f * lid)
            }
        }
        // gövde
        drawRect(Color(0xFF0E0D16), Offset(lx - 4f, top - 4f), Size(bw + 8f, bh + 8f))
        drawRect(Brush.verticalGradient(listOf(Color(0xFF3A3F6A), Color(0xFF1A1C38)), top, top + bh), Offset(lx, top), Size(bw, bh))
        // altın bantlar
        for (fx in listOf(0.12f, 0.88f)) drawRect(Brush.horizontalGradient(listOf(Color(0xFF8A5A08), LEG, Color(0xFF8A5A08)), lx + bw * fx - 9f, lx + bw * fx + 9f),
            Offset(lx + bw * fx - 9f, top), Size(18f, bh))
        drawRect(Brush.verticalGradient(listOf(LEG, Color(0xFF8A5A08)), top + bh - 16f, top + bh), Offset(lx, top + bh - 16f), Size(bw, 16f))
        // perçinler
        for (fx in listOf(0.12f, 0.88f)) for (fy in listOf(0.2f, 0.5f, 0.8f)) {
            drawCircle(Color(0xFF5A3A04), 5f, Offset(lx + bw * fx, top + bh * fy)); drawCircle(Color(0xFFFFF0B0), 2.5f, Offset(lx + bw * fx - 1f, top + bh * fy - 1f))
        }
        // kapak (kalkarken yukarı ve geriye)
        val lidUp = lid * h * 0.22f
        val lh = h * 0.16f; val ly = top - lh - lidUp
        val lidPath = Path().apply {
            moveTo(lx - 8f, ly + lh); lineTo(lx + bw + 8f, ly + lh); lineTo(lx + bw - 6f, ly + 8f)
            quadraticTo(cx, ly - lh * 0.5f, lx + 6f, ly + 8f); close()
        }
        drawPath(lidPath, Color(0xFF0E0D16), style = Stroke(8f))
        drawPath(lidPath, Brush.verticalGradient(listOf(Color(0xFF4A5090), Color(0xFF242650)), ly - lh * 0.4f, ly + lh))
        drawRect(Brush.horizontalGradient(listOf(Color(0xFF8A5A08), LEG, Color(0xFF8A5A08))), Offset(lx - 8f, ly + lh - 14f), Size(bw + 16f, 14f))
        // kilit: kesme elmas
        drawGem(Offset(cx, top + bh * 0.42f - lidUp * 0.15f), bw * 0.13f, t)
        // parıltılar
        for (i in 0 until 4) {
            val a = t * 1.3f + i * 1.7f
            val p = Offset(cx + cos(a) * bw * 0.55f, top + bh * 0.4f + sin(a * 1.3f) * bh * 0.6f)
            val k = (sin(t * 4f + i * 2f) * 0.5f + 0.5f)
            drawLine(Color.White.copy(alpha = k), Offset(p.x - 10f * k, p.y), Offset(p.x + 10f * k, p.y), 2.5f)
            drawLine(Color.White.copy(alpha = k), Offset(p.x, p.y - 10f * k), Offset(p.x, p.y + 10f * k), 2.5f)
        }
    }
}

private fun DrawScope.drawGem(c: Offset, r: Float, t: Float) {
    drawCircle(Brush.radialGradient(listOf(DIA.copy(alpha = 0.6f + 0.3f * sin(t * 3f)), Color.Transparent), c, r * 2.2f), r * 2.2f, c)
    val p = Path().apply { moveTo(c.x - r, c.y - r * 0.35f); lineTo(c.x - r * 0.55f, c.y - r * 0.8f); lineTo(c.x + r * 0.55f, c.y - r * 0.8f); lineTo(c.x + r, c.y - r * 0.35f); lineTo(c.x, c.y + r); close() }
    drawPath(p, Brush.linearGradient(listOf(Color.White, DIA, DIA_D), Offset(c.x - r, c.y - r), Offset(c.x + r, c.y + r)))
    drawPath(p, Color(0xFF0E2A40), style = Stroke(3f))
    drawLine(Color.White.copy(alpha = 0.8f), Offset(c.x - r * 0.55f, c.y - r * 0.8f), Offset(c.x, c.y + r), 2f)
    drawLine(Color.White.copy(alpha = 0.5f), Offset(c.x - r, c.y - r * 0.35f), Offset(c.x + r, c.y - r * 0.35f), 2f)
}

/** Açma tuşu: elmas renkli kabartmalı plaka, kayan parıltı, elmas fiyatı, isteğe bağlı indirim kurdelesi */
@Composable
private fun OpenButton(label: String, price: Int, ribbon: String?, enabled: Boolean, t: Float, onClick: () -> Unit) {
    Box {
        Column(Modifier.width(170.dp).height(64.dp).clip(RoundedCornerShape(4.dp))
            .drawBehind {
                drawRect(Color(0xFF0E0D16))
                val top = if (enabled) Color(0xFF5AC0F0) else Color(0xFF3A3A44); val bot = if (enabled) DIA_D else Color(0xFF22222A)
                drawRect(Brush.verticalGradient(listOf(top, bot)), Offset(3f, 3f), Size(size.width - 6f, size.height - 6f))
                if (enabled) {
                    val u = ((t * 0.4f) % 1.6f) * size.width - size.width * 0.3f
                    drawRect(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.5f), Color.Transparent), Offset(u, 0f), Offset(u + 70f, size.height)),
                        Offset(3f, 3f), Size(size.width - 6f, size.height - 6f))
                }
                drawRect(Color.White.copy(alpha = 0.35f), Offset(3f, 3f), Size(size.width - 6f, 3f))
                drawRect(Color.Black.copy(alpha = 0.35f), Offset(3f, size.height - 8f), Size(size.width - 6f, 5f))
            }
            .clickable(enabled = enabled) { onClick() }.padding(start = 30.dp, top = 6.dp, bottom = 6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            PT(label, 17.sp, Color.White)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon("gem", 15.dp, Color.White); Spacer(Modifier.width(4.dp)); PT(fmt(price), 15.sp, Color.White)
            }
        }
        // V10 hediye kutusu: tek açılış kapalı, onlu açılış açık kutu
        ArtImage(if (ribbon != null) "gift_open" else "gift_closed", Modifier.align(Alignment.CenterStart).padding(start = 6.dp).size(38.dp))
        if (ribbon != null) Box(Modifier.align(Alignment.TopEnd).padding(top = 0.dp).graphicsLayer { translationY = -18f; translationX = 10f; rotationZ = 8f }
            .clip(RoundedCornerShape(2.dp)).background(Color(0xFFE0302A)).padding(horizontal = 6.dp, vertical = 2.dp)) { PT(ribbon, 10.sp, Color.White) }
    }
}

/** Kaplama önizlemesi: karakter (kahraman çizimi) ya da araç (V8 cip) renk matrisiyle; efsanevide dönen hale */
@Composable
fun SkinPreview(id: String, modifier: Modifier, t: Float, small: Boolean = false) {
    val ctx = LocalContext.current
    val vehicle = id.startsWith("vs_")
    // karakterin 2B resmi kalmadı (V18): kaplama, oyundaki 3B modelin portresi üstünde gösterilir
    val img = if (vehicle) remember { SpriteCache.get(ctx, "x/car") } else rememberPortrait("kael")
    val mtx = remember(id) { Skins.matrix(id)?.let { ColorFilter.colorMatrix(ColorMatrix(it)) } }
    val rar = com.zenvex.online.game.Skins.trail(id) != 0
    Box(modifier.clip(RoundedCornerShape(3.dp)).background(Brush.radialGradient(listOf(if (rar) LEG.copy(alpha = 0.35f) else EPIC.copy(alpha = 0.3f), Color(0xFF10101C))))
        .border(2.dp, if (rar) LEG.copy(alpha = 0.7f) else EPIC.copy(alpha = 0.6f), RoundedCornerShape(3.dp)), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            if (rar) rotate(t * 30f) {
                for (i in 0 until 6) {
                    val a = i * PI.toFloat() / 3
                    drawLine(LEG.copy(alpha = 0.18f), center, Offset(center.x + cos(a) * size.width, center.y + sin(a) * size.width), size.width * 0.08f)
                }
            }
            if (img != null) {
                val k = minOf(size.width / img.width, size.height / img.height) * (if (small) 0.9f else 0.85f)
                val dw = img.width * k; val dh = img.height * k
                drawImage(img, IntOffset.Zero, IntSize(img.width, img.height), IntOffset(((size.width - dw) / 2).toInt(), ((size.height - dh) / 2).toInt()),
                    IntSize(dw.toInt(), dh.toInt()), colorFilter = mtx, filterQuality = FilterQuality.None)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Collection(data: JSONObject, equip: (String, String) -> Unit) {
    val t = rememberTime()
    val skins = data.optJSONArray("skins").objs()
    Column(Modifier.fillMaxSize().padding(top = 8.dp).verticalScroll(rememberScrollState())) {
        for ((kind, title) in listOf("char" to "Karakter Kaplamaları", "vehicle" to "Araç Kaplamaları")) {
            PT(title, 16.sp, Px.Orange)
            Spacer(Modifier.height(4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (s in skins.filter { it.optString("kind") == kind }) {
                    val owned = s.optBoolean("owned"); val eq = s.optBoolean("equipped")
                    val col = if (s.optInt("rarity") >= 3) LEG else EPIC
                    Column(Modifier.width(176.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xCC14122A))
                        .border(2.dp, if (eq) Px.Name else col.copy(alpha = if (owned) 0.7f else 0.25f), RoundedCornerShape(3.dp)).padding(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box {
                                SkinPreview(s.optString("id"), Modifier.size(64.dp), t)
                                if (!owned) Box(Modifier.size(64.dp).background(Color(0x99000000)), contentAlignment = Alignment.Center) { Icon("lock", 22.dp, Px.Sub) }
                            }
                            Spacer(Modifier.width(6.dp))
                            Column {
                                PT(s.optString("name"), 12.sp, col, maxLines = 2)
                                PT(if (s.optInt("rarity") >= 3) "Efsanevi" else "Destansı", 10.sp, Px.Sub)
                            }
                        }
                        PT(s.optString("desc"), 10.sp, Px.Text, maxLines = 2)
                        Spacer(Modifier.height(4.dp))
                        when {
                            eq -> PxButton("Çıkar", Modifier.fillMaxWidth(), Px.Dark, height = 30.dp, size = 12.sp) { equip("", kind) }
                            owned -> PxButton("Giy", Modifier.fillMaxWidth(), Px.Green, height = 30.dp, size = 12.sp) { equip(s.optString("id"), kind) }
                            s.optInt("season") > 0 -> PT("Sezon ${s.optInt("season")} Biletinde", 10.sp, Px.Sub)
                            else -> PT("Elmas Sandığından Çıkar", 10.sp, Px.Sub)
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

/** Sonuç: kartlar sırayla çevrilir, arkalarında nadirlik ışını; efsanevide altın patlama ve "Efsanevi!" yazısı */
@Composable
private fun BoxScope.RevealOverlay(results: List<String>, data: JSONObject, t: Float, done: () -> Unit, fixed: Float? = null) {
    val start = remember { t }
    val el = fixed ?: (t - start)
    val skins = data.optJSONArray("skins").objs().associateBy { it.optString("id") }
    val legend = results.any { skins[it]?.optInt("rarity") == 3 }
    Box(Modifier.matchParentSize().background(Color(0xD0050410)).clickable(remember { MutableInteractionSource() }, null) { if (el > 0.3f * results.size + 0.6f) done() },
        contentAlignment = Alignment.Center) {
        if (legend && el > 0.3f) Canvas(Modifier.fillMaxSize()) {
            rotate(t * 20f) {
                for (i in 0 until 16) {
                    val a = i * PI.toFloat() / 8
                    drawLine(LEG.copy(alpha = 0.12f), center, Offset(center.x + cos(a) * size.width, center.y + sin(a) * size.width), size.width * 0.05f)
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (legend) PT("Efsanevi!", 34.sp, LEG, outline = true)
            else PT("Sandık Açıldı", 26.sp, DIA, outline = true)
            Spacer(Modifier.height(10.dp))
            val rows = results.chunked(5)
            for ((ri, row) in rows.withIndex()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((ci, code) in row.withIndex()) {
                        val i = ri * 5 + ci
                        val flip = ((el - 0.25f * i) / 0.3f).coerceIn(0f, 1f)
                        RevealCard(code, skins[code], flip, t)
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            if (el > 0.3f * results.size + 0.6f) PT("Devam Etmek İçin Dokun", 13.sp, Px.Sub)
        }
    }
}

/** Nadirlik ışını: ui/beam_<r>.png şeridinden 7 kare, 12 fps döngü (ışık toplamalı çizilir). */
@Composable
private fun RarityBeam(r: Int, t: Float, modifier: Modifier) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val img = remember(r) { UiArt.image(ctx, "beam_$r") } ?: return
    Canvas(modifier) {
        val fw = img.width / 7
        val f = (t * 12f).toInt() % 7
        val k = minOf(size.width / fw, size.height / img.height)
        val w = fw * k; val h = img.height * k
        drawImage(img, androidx.compose.ui.unit.IntOffset(f * fw, 0), androidx.compose.ui.unit.IntSize(fw, img.height),
            androidx.compose.ui.unit.IntOffset(((size.width - w) / 2).toInt(), ((size.height - h) / 2).toInt()), androidx.compose.ui.unit.IntSize(w.toInt(), h.toInt()),
            blendMode = androidx.compose.ui.graphics.BlendMode.Plus, filterQuality = androidx.compose.ui.graphics.FilterQuality.None)
    }
}

@Composable
private fun RevealCard(code: String, skin: JSONObject?, flip: Float, t: Float) {
    val itemId = code.substringBefore(':'); val count = code.substringAfter(':', "1")
    val rarity = when {
        skin != null -> skin.optInt("rarity"); itemId == "gold" -> 0
        itemId in setOf("ring_titan", "titan_shard") -> 3; itemId in setOf("neck_dark", "dark_crystal", "potion_power", "chest_military") -> 2; else -> 1
    }
    val col = when (rarity) { 3 -> LEG; 2 -> EPIC; 1 -> RARE; else -> Color(0xFFD8D4C4) }
    val front = flip > 0.5f
    Box(Modifier.width(112.dp).height(132.dp).graphicsLayer { rotationY = (1f - flip) * 180f; cameraDistance = 12f * density }) {
        if (!front) Box(Modifier.fillMaxSize().clip(RoundedCornerShape(4.dp)).background(Brush.verticalGradient(listOf(Color(0xFF2A2F6A), Color(0xFF14123A))))
            .border(2.dp, DIA.copy(alpha = 0.6f), RoundedCornerShape(4.dp)), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(50.dp)) { drawGem(center, size.width * 0.35f, t) }
        } else Column(Modifier.fillMaxSize().clip(RoundedCornerShape(4.dp))
            .background(Brush.verticalGradient(listOf(col.copy(alpha = 0.45f), Color(0xFF10101C))))
            .border(2.dp, col, RoundedCornerShape(4.dp)).padding(5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(70.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    drawCircle(Brush.radialGradient(listOf(col.copy(alpha = 0.6f), Color.Transparent)), size.width * 0.55f)
                }
                // V10 nadirlik ışını (beyaz / mavi / mor / altın)
                RarityBeam(when (rarity) { 3 -> 4; 2 -> 3; 1 -> 2; else -> 0 }, t, Modifier.fillMaxSize())
                when {
                    skin != null -> SkinPreview(code, Modifier.size(66.dp), t, small = true)
                    itemId == "gold" -> Icon("coin", 46.dp, LEG)
                    else -> ItemArt(itemId, Modifier.fillMaxSize())
                }
            }
            PT(skin?.optString("name") ?: itemName(itemId), 11.sp, col, align = TextAlign.Center, maxLines = 2)
            if (skin == null) PT("×" + fmt(count.toIntOrNull() ?: 1), 13.sp, Px.Text)
            else PT(if (rarity >= 3) "Efsanevi Kaplama" else "Destansı Kaplama", 9.sp, Px.Sub)
        }
    }
}

private fun itemName(id: String): String = when (id) {
    "gold" -> "Altın"; "ring_titan" -> "Karanlık Yüzük"; "titan_shard" -> "Titan Parçası"; "neck_dark" -> "Karanlık Kolye"
    "dark_crystal" -> "Karanlık Kristal"; "potion_power" -> "Güç İksiri"; "chest_military" -> "Askerî Sandık"; "medkit" -> "İlk Yardım Kiti"
    "potion_heal" -> "Can İksiri"; else -> id
}

/** Önizleme (Paparazzi): sandık ana ekranı ya da açılış sonucu */
@Composable
internal fun CratePreview(data: JSONObject, tab: Int = 0, reveal: List<String> = emptyList()) {
    CrateView(data, tab, if (reveal.isEmpty()) Phase.Idle else Phase.Reveal, reveal, 21, {}, {}, { _, _ -> }, {}, {}, { _, _ -> }, revealAt = 10f)
}
