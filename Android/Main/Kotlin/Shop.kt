package com.zenvex.online.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenvex.online.game.Account
import com.zenvex.online.game.Events
import com.zenvex.online.game.GameSession
import com.zenvex.online.game.Mode
import com.zenvex.online.game.Pass
import com.zenvex.online.game.Store
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import org.json.JSONArray
import org.json.JSONObject

private val GEM = Color(0xFF7FE0FF)
private val GOLD = Color(0xFFFFC83A)
private val VIP = Color(0xFFE6B4FF)

@Composable
fun ShopScreen(close: () -> Unit, startTab: Int = 0) {
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(tick) { Store.refresh() }
    ShopView(Store.state.value, Account.loggedIn, Pass.now(), startTab, close) { tick++ }
}

@Composable
internal fun ShopView(s: JSONObject?, loggedIn: Boolean, now: Long, startTab: Int, close: () -> Unit, refresh: () -> Unit) {
    var tab by remember { mutableIntStateOf(startTab) }
    val t = rememberTime()
    ScreenFrame("Mağaza", "crate", close, bg = if (UiArt.has(LocalContext.current, "shop_bg")) "shop_bg" else null) {
        if (!loggedIn) { PT("Mağaza İçin Hesabına Gir", 18.sp, Px.Sub); return@ScreenFrame }
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // sol: sekmeler
            Column(Modifier.width(150.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val offers = s?.optJSONArray("offers")?.length() ?: 0
                listOf(Triple("Öne Çıkan", "star", offers), Triple("Elmas", "gem", 0), Triple("Paketler", "crate", offers),
                    Triple("Kartlar", "calendar", if (s?.optJSONArray("cards")?.objs()?.any { it.optBoolean("claimable") } == true) 1 else 0),
                    Triple("Sezon Bileti", "pass", 0)).forEachIndexed { i, (n, ic, badge) ->
                    val on = i == tab
                    Row(Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(4.dp))
                        .background(if (on) Brush.horizontalGradient(listOf(Color(0xFF6A4A16), Color(0xFF2A2012))) else Brush.horizontalGradient(listOf(Px.PanelDark, Px.PanelDark)))
                        .border(1.dp, if (on) GOLD.copy(alpha = 0.7f) else Color(0x33FFFFFF), RoundedCornerShape(4.dp))
                        .clickable { tab = i }.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        // sekme görselleri numarasıyla; VIP sekmesi kalktığı için Sezon Bileti (4) görseli shoptab_5
                        val art = "shoptab_${if (i == 4) 5 else i}"
                        if (UiArt.has(LocalContext.current, art)) ArtImage(art, Modifier.size(26.dp)) else Icon(ic, 22.dp, if (on) GOLD else Px.Sub)
                        Spacer(Modifier.width(6.dp))
                        PT(n, 15.sp, if (on) Color.White else Px.Sub, Modifier.weight(1f))
                        if (badge > 0) Box(Modifier.size(10.dp).clip(RoundedCornerShape(5.dp)).background(Color(0xFFE04040)
                            .copy(alpha = 0.6f + 0.4f * sin(t * 5f))))
                    }
                }
            }
            // sağ: içerik
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                if (s == null) { PT("Yükleniyor…", 16.sp, Px.Sub); return@Column }
                val products = s.optJSONArray("products").objs().associateBy { it.optString("id") }
                when (tab) {
                    0 -> Featured(s, products, now, t) { tab = it }
                    1 -> GemsTab(products, t)
                    2 -> PacksTab(s, products, now, t)
                    3 -> CardsTab(s, products, now, refresh)
                    else -> PassTab(s, products, t)
                }
            }
        }
    }
}

/** Ürün kartı: parlak kenar, kayan ışık, köşede "İlk alım 2×" kurdelesi, altta fiyat tuşu */
@Composable
private fun ProductCard(modifier: Modifier, accent: Color, t: Float, ribbon: String? = null, price: String, priceEnabled: Boolean = true,
                        onBuy: () -> Unit, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.clip(RoundedCornerShape(6.dp)).background(Brush.verticalGradient(listOf(accent.copy(alpha = 0.22f), Color(0xF0121014))))
        .border(1.5.dp, accent.copy(alpha = 0.55f + 0.2f * sin(t * 2f)), RoundedCornerShape(6.dp))) {
        Canvas(Modifier.matchParentSize()) {
            val u = ((t * 0.35f) % 1.6f - 0.3f) * size.width
            drawRect(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.10f), Color.Transparent),
                Offset(u - 60f, 0f), Offset(u + 60f, size.height)))
        }
        Column(Modifier.fillMaxSize().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center, content = content)
            PxButton(price, Modifier.fillMaxWidth(), if (priceEnabled) Px.Green else Px.Dark, size = 16.sp, height = 38.dp,
                enabled = priceEnabled) { onBuy() }
        }
        if (ribbon != null) Box(Modifier.align(Alignment.TopEnd).padding(4.dp).clip(RoundedCornerShape(3.dp))
            .background(Brush.horizontalGradient(listOf(Color(0xFFD02A20), Color(0xFFFF7A2A)))).padding(horizontal = 6.dp, vertical = 2.dp)) {
            PT(ribbon, 11.sp, Color.White)
        }
    }
}

private fun fmtLeftMs(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val d = s / 86400; val h = s % 86400 / 3600; val m = s % 3600 / 60; val sec = s % 60
    return if (d > 0) "$d${com.zenvex.online.game.I18n.t("g")} %02d:%02d:%02d".format(h, m, sec) else "%02d:%02d:%02d".format(h, m, sec)
}

@Composable
private fun Contents(p: JSONObject) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (p.optInt("gems") > 0) Row(verticalAlignment = Alignment.CenterVertically) { Icon("gem", 18.dp, GEM); PT(" ${fmtL(p.optLong("gems"))} Elmas", 14.sp, GEM) }
        if (p.optLong("gold") > 0) Row(verticalAlignment = Alignment.CenterVertically) { Icon("coin", 18.dp, GOLD); PT(" ${fmtL(p.optLong("gold"))} Altın", 14.sp, GOLD) }
        val items = p.optJSONArray("items").objs()
        if (items.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            for (it in items.take(5)) Box {
                ItemSlot(it.optString("id"), it.optInt("n"), size = 40.dp)
            }
        }
    }
}

@Composable
private fun Featured(s: JSONObject, products: Map<String, JSONObject>, now: Long, t: Float, goTab: (Int) -> Unit) {
    val offers = s.optJSONArray("offers").objs()
    if (offers.isEmpty()) {
        PxPanel(Modifier.fillMaxWidth()) {
            PT("Sınırlı Süreli Paketler", 18.sp, GOLD)
            PT("5., 10. ve 25. seviyeye ulaşınca sana özel, süreli bir paket açılır. Şimdilik elmas paketlerine göz at: her paketin ilk alımında elmaslar 2 katı!",
                14.sp, Px.Text, maxLines = 3)
            Spacer(Modifier.height(6.dp))
            PxButton("Elmas Paketleri", icon = "gem", color = Px.Blue) { goTab(1) }
        }
    }
    for (o in offers) {
        val p = products[o.optString("id")] ?: continue
        val left = o.optLong("ends") - now
        ProductCard(Modifier.fillMaxWidth().height(220.dp), GOLD, t, ribbon = "SÜRELİ", price = Store.price(p.optDouble("price")),
            onBuy = { Store.buy(p.optString("id")) }) {
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(130.dp), contentAlignment = Alignment.Center) {
                    val art = p.optString("id")
                    if (UiArt.has(LocalContext.current, art)) ArtImage(art, Modifier.size(126.dp).graphicsLayer { rotationZ = sin(t * 1.5f) * 2f })
                    else Icon("crate", 90.dp, GOLD)
                }
                Column(Modifier.weight(1f)) {
                    PT(p.optString("title"), 24.sp, GOLD, outline = true)
                    Row(verticalAlignment = Alignment.CenterVertically) { Icon("clock", 16.dp, Color(0xFFFF7A6A)); PT(" Kalan: ${fmtLeftMs(left)}", 15.sp, Color(0xFFFF7A6A)) }
                    PT("5 Katı Değerinde. Bir Daha Gelmez!", 13.sp, Px.Sub)
                    Spacer(Modifier.height(4.dp))
                    Contents(p)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun GemsTab(products: Map<String, JSONObject>, t: Float) {
    val gems = products.values.filter { it.optString("kind") == "gems" }
    for (row in gems.chunked(3)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((i, p) in row.withIndex()) {
                val id = p.optString("id")
                val bonus = p.optJSONObject("meta")?.optInt("bonus") ?: 0
                ProductCard(Modifier.weight(1f).height(200.dp), GEM, t + i, ribbon = if (p.optBoolean("first")) "İLK ALIM 2×" else if (bonus > 0) "+%$bonus" else null,
                    price = Store.price(p.optDouble("price")), onBuy = { Store.buy(id) }) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        val tier = gems.indexOf(p)
                        if (UiArt.has(LocalContext.current, "gems_${tier + 1}")) ArtImage("gems_${tier + 1}", Modifier.size(84.dp))
                        else Icon("gem", (40 + tier * 8).dp, GEM)
                        PT(fmtL(p.optLong("gems")), 22.sp, GEM, outline = true)
                        PT(p.optString("title"), 12.sp, Px.Sub)
                    }
                }
            }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
        Spacer(Modifier.height(8.dp))
    }
    PT("Fiyatlara vergiler dahildir, içerik postana gelir. Tüm ürünler tek seferliktir, otomatik yenilenmez.", 12.sp, Px.Sub, maxLines = 2)
}

@Composable
private fun PacksTab(s: JSONObject, products: Map<String, JSONObject>, now: Long, t: Float) {
    val offers = s.optJSONArray("offers").objs().associateBy { it.optString("id") }
    val lv = com.zenvex.online.game.GameSession.hud()[com.zenvex.online.game.Native.LEVEL].toInt()
    for (p in products.values.filter { it.optString("kind") == "pack" }) {
        val id = p.optString("id")
        val m = p.optJSONObject("meta") ?: JSONObject()
        val o = offers[id]
        val need = m.optInt("level")
        val state = when { o != null -> "Kalan: ${fmtLeftMs(o.optLong("ends") - now)}"; lv < need -> "Seviye $need'de açılır (${m.optInt("hours")} saat)"; else -> "Süresi doldu ya da alındı" }
        ProductCard(Modifier.fillMaxWidth().height(170.dp), if (o != null) GOLD else Color(0xFF6A6A70), t, price = Store.price(p.optDouble("price")),
            priceEnabled = o != null, onBuy = { Store.buy(id) }) {
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    PT(p.optString("title"), 20.sp, if (o != null) GOLD else Px.Sub)
                    PT(state, 13.sp, if (o != null) Color(0xFFFF7A6A) else Px.Sub)
                }
                Contents(p)
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun CardsTab(s: JSONObject, products: Map<String, JSONObject>, now: Long, changed: () -> Unit) {
    val cards = s.optJSONArray("cards").objs().associateBy { it.optString("id") }
    val t = rememberTime()
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        for (p in products.values.filter { it.optString("kind") == "card" }) {
            val id = p.optString("id")
            val m = p.optJSONObject("meta") ?: JSONObject()
            val c = cards[id]
            val days = m.optInt("days")
            val total = p.optInt("gems") + m.optInt("daily_gems") * days
            ProductCard(Modifier.weight(1f).height(268.dp), if (id == "card_month") GOLD else Color(0xFFDCE4EE), t,
                ribbon = "TOPLAM ${fmtL(total.toLong())} ELMAS", price = Store.price(p.optDouble("price")), onBuy = { Store.buy(id) }) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (UiArt.has(LocalContext.current, id)) ArtImage(id, Modifier.size(90.dp)) else Icon("calendar", 60.dp, GOLD)
                    PT(p.optString("title"), 20.sp, Color.White)
                    PT("Anında ${p.optInt("gems")} elmas", 13.sp, GEM)
                    PT("$days gün boyunca her gün ${m.optInt("daily_gems")} elmas + ${fmtL(m.optLong("daily_gold"))} altın" +
                        (if (m.has("daily_items")) " + kahraman nişanı" else ""), 12.sp, Px.Text, maxLines = 2, align = androidx.compose.ui.text.style.TextAlign.Center)
                    if (c != null) {
                        PT("Aktif · ${fmtLeftMs(c.optLong("ends") - now)}", 12.sp, Px.Name)
                        if (c.optBoolean("claimable")) PxButton("Bugünkü Ödülü Al", color = Px.Orange, size = 14.sp, height = 34.dp) { Store.claimCards(changed) }
                    }
                }
            }
        }
    }
    PT("Kartlar tek seferlik satın almadır: abonelik değildir, otomatik yenilenmez. Alınmayan günlük ödüller 3 güne kadar birikir; kart bitmeden yeniden alırsan süresi uzar.", 12.sp, Px.Sub, maxLines = 2)
}

@Composable
private fun PassTab(s: JSONObject, products: Map<String, JSONObject>, t: Float) {
    val pass = s.optJSONObject("pass") ?: JSONObject()
    val normal = pass.optBoolean("normal"); val elite = pass.optBoolean("elite")
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        products["pass_vip"]?.let { p ->
            ProductCard(Modifier.weight(1f).height(280.dp), VIP, t, price = if (normal || elite) "Sende" else Store.price(p.optDouble("price")),
                priceEnabled = !normal && !elite, onBuy = { Store.buy("pass_vip") }) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (UiArt.has(LocalContext.current, "ticket_vip")) ArtImage("ticket_vip", Modifier.size(90.dp)) else Icon("pass", 60.dp, VIP)
                    PT("VIP Bilet", 22.sp, VIP)
                    PT("Bu sezonun bütün premium ödüllerini ve çerçevesini açar.", 13.sp, Px.Text, maxLines = 2, align = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
        }
        val upgrade = normal && !elite
        val pid = if (upgrade) "pass_upgrade" else "pass_premium"
        products[pid]?.let { p ->
            ProductCard(Modifier.weight(1f).height(280.dp), GOLD, t + 1, ribbon = "EN İYİ", price = if (elite) "Sende" else Store.price(p.optDouble("price")),
                priceEnabled = !elite, onBuy = { Store.buy(pid) }) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (UiArt.has(LocalContext.current, "ticket_premium")) ArtImage("ticket_premium", Modifier.size(90.dp)) else Icon("crown", 60.dp, GOLD)
                    PT(if (upgrade) "Premium'a Yükselt" else "Premium Bilet", 22.sp, GOLD)
                    PT("Premium ödüller + anında 10.000 kademe XP'si + sezon çerçevesi", 13.sp, Px.Text, maxLines = 3,
                        align = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
        }
    }
    PT("Bilet, şu an oynadığın sunucudaki karakterinde açılır.", 12.sp, Px.Sub)
}

private val PGOLD = Color(0xFFFFC83A)
private val PGOLD_D = Color(0xFF8A5A08)
private val PBLUE = Color(0xFF6AB8FF)

// =========================================================================== sezon bileti
@Composable
fun PassScreen(back: () -> Unit) {
    var tick by remember { mutableIntStateOf(0) }
    var now by remember { mutableLongStateOf(Pass.now()) }
    LaunchedEffect(Unit) { while (true) { now = Pass.now(); kotlinx.coroutines.delay(1000) } }
    // lobiden de açılır: oyuna girmeden de sezonun adı ve bitişi gelsin
    LaunchedEffect(Unit) { if (Pass.ends == 0L) Pass.sync() }
    var shop by remember { mutableStateOf(false) }
    val p = remember(tick, Pass.ends) { GameSession.ui("pass") }
    PassView(p, Pass.name, Pass.ends, now, back, changed = { tick++ },
        buy = { shop = true },
        claim = { tier, premium, server -> Pass.claim(tier, premium, server) { tick++ } })
    // V15: bilet gerçek parayla Mağaza'nın Sezon Bileti sekmesinden alınır
    if (shop) com.zenvex.online.ui.ShopScreen({ shop = false; Pass.sync(); tick++ }, startTab = 4)
}

/** Süre yazısı: "12 Gün 4 Saat", "3 Saat 12 Dk", "8 Dk 20 Sn" */
fun fmtLeft(ms: Long): String {
    if (ms <= 0) return "Bitti"
    val s = ms / 1000; val d = s / 86400; val h = s % 86400 / 3600; val m = s % 3600 / 60
    return when { d > 0 -> "$d Gün $h Saat"; h > 0 -> "$h Saat $m Dk"; else -> "$m Dk ${s % 60} Sn" }
}

/** Türkiye saatiyle bir sonraki gece yarısı / Pazartesi gece yarısı */
internal fun nextDay(now: Long): Long { val tr = now + 3 * 3_600_000L; return (tr / 86_400_000L + 1) * 86_400_000L - 3 * 3_600_000L }
internal fun nextWeek(now: Long): Long {
    val day = (now + 3 * 3_600_000L) / 86_400_000L
    val wk = (day + 3) / 7
    return ((wk + 1) * 7 - 3) * 86_400_000L - 3 * 3_600_000L
}

@Composable
internal fun PassView(
    p: JSONObject, season: String, ends: Long, now: Long, back: () -> Unit, changed: () -> Unit,
    buy: () -> Unit, claim: (Int, Boolean, Boolean) -> Unit, startTab: Int = 0,
) {
    var tab by remember { mutableIntStateOf(startTab) }
    val t = rememberTime()
    // sezon teması: korların, sezon adının ve sekme çizgisinin rengi (Sezon 1: eski altın)
    val theme = p.optJSONObject("theme")
    val main = theme?.let { Color(it.optInt("color") or 0xFF000000.toInt()) } ?: Color(0xFFFF9A3A)
    val accent = theme?.let { Color(it.optInt("accent") or 0xFF000000.toInt()) } ?: Px.Orange
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF241A10), Color(0xFF120E0A), Color(0xFF0A0806))))
        .clickable(remember { MutableInteractionSource() }, null) {}) {
        // V10 arka plan: ufuktaki kaleye giden yıkık otoyol (karartılmış); üstünde yükselen korlar
        LiveScene(SceneKind.VAULT, dim = 0.45f)
        Canvas(Modifier.fillMaxSize()) {
            // kartların ardı sakin kalır: ufkun altındaki parlak yol karanlığa gömülür
            drawRect(Brush.verticalGradient(0.30f to Color.Transparent, 0.58f to Color(0xF20E0B0A)))
            if (theme != null) drawRect(Brush.verticalGradient(listOf(main.copy(alpha = 0.30f), Color.Transparent, main.copy(alpha = 0.12f))))
            for (i in 0 until 40) {
                val sx = ((i * 97) % 100) / 100f * size.width
                val sp = 0.04f + (i % 7) * 0.012f
                val y = size.height * (1f - ((t * sp + i * 0.137f) % 1f))
                val a = 0.25f + 0.25f * sin(t * 2f + i)
                drawCircle(main.copy(alpha = a), 1.5f + (i % 3), Offset(sx + sin(t + i) * 12f, y))
            }
        }
        Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp)) {
            PassHeader(p, season, accent, ends, now, back, buy)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                val claimable = countClaimable(p)
                PassPageTab("Ödüller", "crown", tab == 0, claimable) { tab = 0 }
                PassPageTab("Günlük", "calendar", tab == 1, 0, "q_daily") { tab = 1 }
                PassPageTab("Haftalık", "star", tab == 2, 0, "q_weekly") { tab = 2 }
                PassPageTab("Sezon", "flame", tab == 3, 0, "q_season") { tab = 3 }
                Spacer(Modifier.weight(1f))
                when (tab) {
                    1 -> PT("Yenilenmeye: ${fmtLeft(nextDay(now) - now)}", 13.sp, Px.Sub)
                    2 -> PT("Yenilenmeye: ${fmtLeft(nextWeek(now) - now)}", 13.sp, Px.Sub)
                    3 -> PT("Sezon Sonuna Kadar", 13.sp, Px.Sub)
                    else -> {
                        val s = p.optJSONArray("xp_steps")
                        fun step(i: Int, d: Int) = fmt(s?.optInt(i, d) ?: d)
                        PT("Kademe 1-10: ${step(0, 1000)} · 11-20: ${step(1, 2000)} · 21-30: ${step(2, 5000)} XP", 12.sp, Px.Sub)
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxSize()) {
                when (tab) {
                    0 -> RewardTrack(p, t, claim)
                    1 -> QuestColumn(p.optJSONArray("daily"))
                    2 -> QuestColumn(p.optJSONArray("weekly"))
                    else -> QuestColumn(p.optJSONArray("season"))
                }
            }
        }
    }
}

private fun countClaimable(p: JSONObject): Int {
    val prem = p.optBoolean("normal") || p.optBoolean("elite")
    var n = 0
    for (r in p.optJSONArray("rewards").objs()) {
        if (!r.optBoolean("reached")) continue
        if (!r.optBoolean("free_claimed")) n++
        if (prem && !r.optBoolean("premium_claimed")) n++
    }
    return n
}

@Composable
private fun PassHeader(p: JSONObject, season: String, accent: Color, ends: Long, now: Long, back: () -> Unit, buy: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        CloseButton(40.dp) { back() }
        Spacer(Modifier.width(10.dp))
        TierBadge(p.optInt("tier"), 62.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PT("Sezon Bileti", 24.sp, PGOLD, outline = true)
                Spacer(Modifier.width(10.dp))
                PT(season, 14.sp, accent)
            }
            PT(if (ends > 0) "Sezon Bitimine: ${fmtLeft(ends - now)}" else "Sezon Bilgisi Yükleniyor…", 12.sp, Px.Sub)
            Spacer(Modifier.height(4.dp))
            val per = p.optInt("xp_per_tier", 1000)
            val max = p.optInt("tier") >= p.optInt("tiers", 30)
            XpBar(if (max) 1f else p.optInt("xp") / per.toFloat(), if (max) "Son Kademe!" else "Kademe ${p.optInt("tier")} / ${p.optInt("tiers")} · ${fmt(p.optInt("xp"))} / ${fmt(per)} XP",
                Modifier.width(330.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 10.dp)) {
            Icon("gem", 20.dp, GEM); Spacer(Modifier.width(4.dp)); PT(fmt(p.optInt("gems")), 17.sp, GEM)
        }
        val normal = p.optBoolean("normal"); val elite = p.optBoolean("elite")
        // V15: biletler gerçek parayla Mağaza'dan
        if (!Mode.online) {
            // bilet gerçek parayla satılır: mağaza açılana dek premium yol yalnız gösterilir
            PT("Premium Yol Çevrimiçi Sürümle Açılacak", 11.sp, Px.Sub, Modifier.width(150.dp), maxLines = 2, align = TextAlign.Center)
            return@Row
        }
        TicketCard("VIP Bilet", "Tüm Premium Ödüller", com.zenvex.online.game.Store.price(99.99), normal || elite, false) { buy() }
        Spacer(Modifier.width(8.dp))
        TicketCard("Premium Bilet", "Premium + 10.000 XP", com.zenvex.online.game.Store.price(if (normal) 99.99 else 199.99),
            elite, true) { buy() }
    }
}

/** Kademe rozeti: altıgen, altın kenar, dönen ışık */
@Composable
private fun TierBadge(tier: Int, size: Dp) {
    val t = rememberTime()
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c = center; val r = this.size.minDimension / 2
            fun hex(rr: Float) = Path().apply {
                for (i in 0 until 6) {
                    val a = PI.toFloat() / 3 * i - PI.toFloat() / 2
                    val x = c.x + cos(a) * rr; val y = c.y + sin(a) * rr
                    if (i == 0) moveTo(x, y) else lineTo(x, y)
                }
                close()
            }
            drawPath(hex(r), Color(0xFF15140F))
            drawPath(hex(r * 0.9f), Brush.linearGradient(listOf(Color(0xFFFFF0B0), PGOLD, PGOLD_D), Offset(0f, 0f), Offset(this.size.width, this.size.height)))
            drawPath(hex(r * 0.72f), Brush.radialGradient(listOf(Color(0xFF3A2A12), Color(0xFF1A120A)), c, r))
            val a = t * 1.4f
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.7f), Color.Transparent), Offset(c.x + cos(a) * r * 0.8f, c.y + sin(a) * r * 0.8f), r * 0.3f),
                r * 0.3f, Offset(c.x + cos(a) * r * 0.8f, c.y + sin(a) * r * 0.8f))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            PT("$tier", (size.value * 0.36f).sp, PGOLD)
            PT("Kademe", (size.value * 0.13f).sp, Px.Sub)
        }
    }
}

/** Bilet XP çubuğu: piksel kenar, dolgu üstünde kayan parıltı */
@Composable
private fun XpBar(k: Float, label: String, modifier: Modifier) {
    val t = rememberTime()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val frame = remember { UiArt.image(ctx, "pass_bar") }
    if (frame != null) {
        // V10 altın uçlu metal şerit: dolgu iç yuvaya (kaynak px: sol 23, sağ 17, üst/alt 9) çizilir
        Box(modifier.height(22.dp).drawBehind {
            drawSlice3(frame, 0f, 0f, size.width, size.height, 51, 59)
            val q = size.height / frame.height
            val x0 = 23 * q; val x1 = size.width - 17 * q; val y0 = 9 * q; val y1 = size.height - 9 * q
            val w = (x1 - x0) * k.coerceIn(0f, 1f)
            drawRect(Brush.verticalGradient(listOf(Color(0xFFFFE07A), PGOLD, Color(0xFFC07A10)), y0, y1), Offset(x0, y0), Size(w, y1 - y0))
            val sx = x0 + (t * 0.6f % 1.4f) * (x1 - x0) - (x1 - x0) * 0.2f
            if (sx in x0..(x0 + w)) drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.55f), Color.Transparent), sx, sx + 40f),
                Offset(sx, y0), Size(minOf(40f, x0 + w - sx), y1 - y0))
        }) { PT(label, 11.sp, Color.White, Modifier.align(Alignment.Center), outline = true) }
        return
    }
    Box(modifier.height(18.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFF15140F)).padding(2.dp)) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(Color(0xFF2A241A))
            val w = size.width * k.coerceIn(0f, 1f)
            drawRect(Brush.verticalGradient(listOf(Color(0xFFFFE07A), PGOLD, Color(0xFFC07A10))), size = Size(w, size.height))
            val sx = (t * 0.6f % 1.4f) * size.width - size.width * 0.2f
            if (sx < w) drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.55f), Color.Transparent), sx, sx + 40f),
                Offset(sx, 0f), Size(minOf(40f, w - sx), size.height))
            drawRect(Color.White.copy(alpha = 0.25f), size = Size(w, 2f))
        }
        PT(label, 11.sp, Color.White, Modifier.align(Alignment.Center))
    }
}

/**
 * Bilet kartı (sıradan buton değil): altın/mavi kabartmalı plaka, kayan parlama, taç simgesi, fiyat.
 * Sahipse yeşil "Açık" mührü.
 */
@Composable
private fun TicketCard(title: String, sub: String, price: String, owned: Boolean, elite: Boolean, onClick: () -> Unit) {
    val t = rememberTime()
    val main = if (elite) PGOLD else PBLUE
    val dark = if (elite) Color(0xFF5A3A06) else Color(0xFF14305A)
    Box(Modifier.width(150.dp).height(68.dp).clip(RoundedCornerShape(4.dp))
        .drawBehind {
            drawRect(Color(0xFF15140F))
            drawRect(Brush.verticalGradient(listOf(main.copy(alpha = 0.95f), dark)), Offset(3f, 3f), Size(size.width - 6f, size.height - 6f))
            // kayan parlama
            val u = ((t * 0.35f + if (elite) 0.5f else 0f) % 1.6f) * size.width - size.width * 0.3f
            drawRect(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.45f), Color.Transparent), Offset(u, 0f), Offset(u + 60f, size.height)),
                Offset(3f, 3f), Size(size.width - 6f, size.height - 6f))
            drawRect(Color.White.copy(alpha = 0.35f), Offset(3f, 3f), Size(size.width - 6f, 3f))
            drawRect(Color.Black.copy(alpha = 0.35f), Offset(3f, size.height - 8f), Size(size.width - 6f, 5f))
            // köşe perçinleri
            for ((x, y) in listOf(9f to 9f, size.width - 9f to 9f, 9f to size.height - 12f, size.width - 9f to size.height - 12f)) drawCircle(Color.White.copy(alpha = 0.5f), 3f, Offset(x, y))
            if (elite) {
                val k = 0.5f + 0.5f * sin(t * 3f)
                drawRect(PGOLD.copy(alpha = 0.3f + 0.4f * k), style = Stroke(3f))
            }
        }
        .clickable(enabled = !owned) { onClick() }.padding(horizontal = 10.dp, vertical = 6.dp)) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon("crown", 18.dp, if (elite) Color(0xFF3A2406) else Color.White)
                Spacer(Modifier.width(5.dp))
                PT(title, 14.sp, if (elite) Color(0xFF2A1A04) else Color.White)
            }
            PT(sub, 10.sp, if (elite) Color(0xFF4A3008) else Color(0xFFD8E8FF))
            if (owned) PT("✔ Açık", 13.sp, Color(0xFF8CFF7A))
            else PT(price, 14.sp, if (elite) Color(0xFF1A2A3A) else Color.White)
        }
    }
}

@Composable
private fun PassPageTab(name: String, icon: String, on: Boolean, badge: Int, art: String? = null, onClick: () -> Unit) {
    Box {
        Row(Modifier.clip(RoundedCornerShape(3.dp))
            .background(if (on) Brush.verticalGradient(listOf(Color(0xFF6A4A16), Color(0xFF3A2808))) else Brush.verticalGradient(listOf(Color(0xFF2E2A22), Color(0xFF1E1B16))))
            .border(2.dp, if (on) PGOLD.copy(alpha = 0.8f) else Color(0xFF3A362C), RoundedCornerShape(3.dp))
            .clickable { onClick() }.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (art != null) ArtImage(art, Modifier.size(20.dp)) else Icon(icon, 16.dp, if (on) PGOLD else Px.Sub)
            Spacer(Modifier.width(6.dp))
            PT(name, 14.sp, if (on) Px.Text else Px.Sub, fit = true)
        }
        if (badge > 0) Box(Modifier.align(Alignment.TopEnd).offset(6.dp, (-6).dp).size(18.dp).clip(RoundedCornerShape(9.dp)).background(Color(0xFFE0302A)),
            contentAlignment = Alignment.Center) { PT("$badge", 10.sp, Color.White) }
    }
}

// --------------------------------------------------------------------------- ödül yolu
@Composable
private fun RewardTrack(p: JSONObject, t: Float, claim: (Int, Boolean, Boolean) -> Unit) {
    val rewards = p.optJSONArray("rewards").objs()
    val prem = p.optBoolean("normal") || p.optBoolean("elite")
    val tier = p.optInt("tier")
    val scroll = rememberScrollState()
    val colW = 96.dp
    val px = with(LocalDensity.current) { colW.toPx() }
    LaunchedEffect(Unit) { scroll.scrollTo(((tier - 2).coerceAtLeast(0) * px).toInt()) }
    Row(Modifier.fillMaxSize()) {
        // satır etiketleri
        Column(Modifier.width(74.dp).fillMaxHeight().padding(top = 30.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(3.dp)).background(Color(0x55304050)), contentAlignment = Alignment.Center) {
                PT("Ücretsiz", 12.sp, Px.Text)
            }
            Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(3.dp)).background(Brush.verticalGradient(listOf(Color(0x88A0700E), Color(0x55402A04)))),
                contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon("crown", 16.dp, PGOLD)
                    PT("Premium", 12.sp, PGOLD)
                    if (!prem) Icon("lock", 14.dp, Px.Sub)
                }
            }
        }
        Spacer(Modifier.width(6.dp))
        Row(Modifier.fillMaxHeight().horizontalScroll(scroll)) {
            for (r in rewards) {
                val tr = r.optInt("tier")
                val reached = r.optBoolean("reached")
                Column(Modifier.width(colW).fillMaxHeight().padding(horizontal = 3.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    // kademe düğümü + çizgi
                    Box(Modifier.fillMaxWidth().height(26.dp), contentAlignment = Alignment.Center) {
                        Canvas(Modifier.fillMaxSize()) {
                            val y = size.height / 2
                            drawLine(if (reached) PGOLD else Color(0xFF3A362C), Offset(-6f, y), Offset(size.width + 6f, y), 5f)
                        }
                        // V10 altın kademe düğümü (ulaşılmamışsa soluk)
                        Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) {
                            ArtImage("pass_node", Modifier.fillMaxSize().alpha(if (reached) 1f else 0.35f))
                            PT("$tr", 11.sp, if (tr == tier) Color.White else if (reached) Color(0xFFFFF0C0) else Px.Sub, outline = true)
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    val free = r.optJSONObject("free") ?: JSONObject()
                    RewardSlot(free, reached, r.optBoolean("free_claimed"), true, false, t, Modifier.weight(1f)) { claim(tr, false, byServer(free)) }
                    Spacer(Modifier.height(8.dp))
                    val pr = r.optJSONObject("premium") ?: JSONObject()
                    RewardSlot(pr, reached, r.optBoolean("premium_claimed"), prem, true, t, Modifier.weight(1f)) { claim(tr, true, byServer(pr)) }
                }
            }
        }
    }
}

/** Elmas ve sezon kaplaması sunucuda onaylanır */
private fun byServer(r: JSONObject) = r.optString("type") == "gem" || r.optString("type") == "skin"

@Composable
private fun RewardSlot(r: JSONObject, reached: Boolean, claimed: Boolean, allowed: Boolean, gold: Boolean, t: Float, modifier: Modifier, claim: () -> Unit) {
    val ready = reached && allowed && !claimed
    val rc = rarityCol(r.optInt("rarity"))
    val pulse = if (ready) 0.5f + 0.5f * sin(t * 5f) else 0f
    // V10 kademe kartı: ücretsiz çelik, premium taçlı altın (dokuz parça; köşeler esnemez)
    Box(modifier.fillMaxWidth().metalFrame(px = 1.dp, name = if (gold) "card_premium" else "card_free", corner = 14)
        .then(if (ready) Modifier.border(2.dp, lerp(rc, Color.White, pulse * 0.6f), RoundedCornerShape(3.dp)) else Modifier)
        .clickable(enabled = ready) { claim() }.padding(6.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                if (ready) Canvas(Modifier.fillMaxSize()) {
                    drawCircle(Brush.radialGradient(listOf(rc.copy(alpha = 0.55f * (0.5f + pulse * 0.5f)), Color.Transparent)), size.minDimension * 0.6f)
                }
                when (r.optString("type")) {
                    "gold" -> Icon("coin", 32.dp, PGOLD)
                    "gem" -> Icon("gem", 32.dp, GEM)
                    "skin" -> SkinPreview(r.optString("id"), Modifier.fillMaxSize(), t, small = true)
                    else -> ItemArt(r.optString("id"), Modifier.fillMaxSize())
                }
            }
            PT(r.optString("name"), 10.sp, lerp(rc, Color.White, 0.5f), Modifier.padding(horizontal = 4.dp), align = TextAlign.Center, fit = true)
            PT("×${fmt(r.optInt("count", 1))}", 11.sp, Px.Text)
        }
        when {
            claimed -> Box(Modifier.fillMaxSize().background(Color(0x99000000)), contentAlignment = Alignment.Center) { ArtImage("pass_check", Modifier.size(34.dp)) }
            // kilitli premium: zincirli kart üstte (yarı saydam, ödül seçilebilir), köşede asma kilit
            !allowed -> {
                Box(Modifier.matchParentSize().artBehind("card_locked", alpha = 0.55f))
                ArtImage("pass_lock", Modifier.align(Alignment.TopEnd).size(18.dp))
            }
            ready -> Box(Modifier.align(Alignment.BottomCenter).offset(y = 2.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFF3E8A2A)).padding(horizontal = 8.dp, vertical = 1.dp)) {
                PT("Al", 11.sp, Color.White)
            }
        }
    }
}

private fun rarityCol(r: Int) = when (r) { 1 -> Color(0xFF6AB8FF); 2 -> Color(0xFFC07AFF); 3 -> PGOLD; 4 -> Color(0xFFFF6A5A); else -> Color(0xFFD8D4C4) }
private fun lerp(a: Color, b: Color, k: Float) = Color(a.red + (b.red - a.red) * k, a.green + (b.green - a.green) * k, a.blue + (b.blue - a.blue) * k, 1f)

// --------------------------------------------------------------------------- görev listeleri
@Composable
private fun QuestColumn(list: JSONArray?) {
    val qs = list.objs()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        if (qs.isEmpty()) PT("Görev Yok", 14.sp, Px.Sub)
        for (q in qs) QuestRow(q)
    }
}

@Composable
private fun QuestRow(q: JSONObject) {
    val done = q.optBoolean("done")
    val goal = q.optInt("goal", 1); val prog = q.optInt("progress")
    val icon = when {
        q.optString("id").contains("titan") -> "flame"; q.optString("id").contains("soldier") -> "shield"
        q.optString("id").contains("base") -> "map"; q.optString("id").contains("craft") || q.optString("id").contains("mine") -> "hammer"
        q.optString("id").contains("crate") -> "gift"; q.optString("id").contains("chop") -> "wood"
        q.optString("id").contains("dog") -> "paw"; q.optString("id").contains("level") -> "star"
        q.optString("id").contains("gold") -> "coin"; else -> "skull"
    }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(3.dp)).background(if (done) Color(0x5530602A) else Color(0xCC1E1B16))
        .border(2.dp, if (done) Color(0xFF5AA040) else Color(0xFF3A362C), RoundedCornerShape(3.dp)).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFF2A2620)), contentAlignment = Alignment.Center) {
            Icon(icon, 22.dp, if (done) Px.Name else Px.Orange)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            PT(q.optString("title"), 15.sp, if (done) Px.Sub else Px.Text)
            Spacer(Modifier.height(3.dp))
            Box(Modifier.width(260.dp).height(12.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFF15140F)).padding(1.dp)) {
                Box(Modifier.fillMaxHeight().fillMaxWidth((prog / goal.toFloat()).coerceIn(0f, 1f)).background(if (done) Color(0xFF5AA040) else Px.Orange))
                PT("${fmt(prog)} / ${fmt(goal)}", 9.sp, Color.White, Modifier.align(Alignment.Center))
            }
        }
        RewardChip("crown", "${fmt(q.optInt("pass_xp"))} Bilet XP", PGOLD)
        Spacer(Modifier.width(6.dp))
        RewardChip("coin", fmt(q.optInt("gold")), Color(0xFFFFE07A))
        if (q.optInt("xp") > 0) { Spacer(Modifier.width(6.dp)); RewardChip("star", "${fmt(q.optInt("xp"))} XP", Color(0xFF8CE0FF)) }
        Spacer(Modifier.width(8.dp))
        if (done) ArtImage("pass_check", Modifier.size(28.dp)) else Spacer(Modifier.width(28.dp))
    }
}

@Composable
private fun RewardChip(icon: String, text: String, col: Color) {
    Row(Modifier.clip(RoundedCornerShape(3.dp)).background(Color(0x66000000)).padding(horizontal = 6.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, 13.dp, col); Spacer(Modifier.width(4.dp)); PT(text, 11.sp, col)
    }
}

/** Eşya görseli; atlasta yoksa (yeni eşya, görseli henüz eklenmemiş) türüne uygun simge. */
@Composable
fun ItemArt(id: String, modifier: Modifier) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val has = remember(id) { SpriteCache.get(ctx, "i/$id") != null }
    if (has) SpriteImage("i/$id", modifier)
    else Box(modifier, contentAlignment = Alignment.Center) {
        val icon = when {
            id.startsWith("pants") -> "shirt"; id.contains("ring") -> "star"; id.contains("neck") -> "heart"
            id.contains("helm") -> "shield"; id.startsWith("chest") -> "gift"; else -> "bag"
        }
        Icon(icon, 30.dp, rarityCol(3))
    }
}

/** Etkinlik türü: tema rengi, simge, kısa hikâye, puan kuralı, ödül eşyası öneki (Data.rs ev_<önek>_ring/neck/weapon) */
data class EventInfo(val color: Color, val icon: String, val story: String, val rule: String, val prefix: String, val art: String = "")

val EVENT_INFO = mapOf(
    "blood_moon" to EventInfo(Color(0xFFE0302A), "skull", "Kızıl ay doğdu, zombiler kudurdu. Ne kadar çok ve ne kadar güçlü zombi devirirsen o kadar yükselirsin.",
        "Aylak 1 · Koşucu 2 · Köpek 2 · Zehirli 3 · Karanlık 4 · Tank 8 · Gizemli 10 · Titan 50", "blood", "ev_blood"),
    "titan_hunt" to EventInfo(Color(0xFFE0904A), "flame", "Titanlar uyandı. Dev avcılarının en iyisi kim?", "Her Titan 1.000 Puan", "titan", "ev_titan"),
    "base_storm" to EventInfo(Color(0xFF6AB8FF), "shield", "Devlet üslerine fırtına gibi gir. Askerleri düşür, üsleri ele geçir.", "Asker 10 · Üs Ele Geçirme 500", "base", "ev_base"),
    "scavengers" to EventInfo(Color(0xFF9AD84A), "hammer", "Şehir yağmalanmayı bekliyor. Topla ve üret.", "Ağaç 2 · Üretim 10", "scrap", "ev_scrap"),
    "pack_leader" to EventInfo(Color(0xFFC07AFF), "paw", "Köpeğinle birlikte avlan. Sürünün lideri ol.", "Köpeğinin Her Avı 5 Puan", "pack", "ev_pack"),
    "last_breath" to EventInfo(Color(0xFF7FE0FF), "heart", "Güvenli bölgenin dışında ne kadar dayanabilirsin?", "Güvenli Bölge Dışında Her Saniye 1 Puan", "breath", "ev_breath"),
)

/** 3. sıra ödülü etkinlik silahları (Data.rs ev_<önek>_weapon) */
val EVENT_WEAPON = mapOf("blood" to "Kan Ayı Orağı", "titan" to "Titan Kırıcı Balyoz", "base" to "Fırtına Baltası",
    "scrap" to "Hurdacı Testere Kılıcı", "pack" to "Sürü Lideri Pençesi", "breath" to "Son Nefes Tırpanı")

/**
 * HUD üst ortadaki etkinlik afişi (etkinlik sürüyorsa): dokununca etkinlik penceresi.
 * Canlı: afiş görseli yavaşça kayar, üstünden ışık geçer, alttan etkinlik renginde kıvılcımlar yükselir, simge zıplar;
 * son saatte süre kırmızı yanıp söner. Açılışta yukarıdan kayarak gelir.
 */
@Composable
fun EventBanner(modifier: Modifier, onClick: () -> Unit) {
    val e = Events.current
    if (!e.optBoolean("active")) return
    val info = EVENT_INFO[e.optString("kind")] ?: return
    val t = rememberTime()
    var now by remember { mutableLongStateOf(Pass.now()) }
    LaunchedEffect(Unit) { while (true) { now = Pass.now(); kotlinx.coroutines.delay(1000) } }
    val enter by androidx.compose.animation.core.animateFloatAsState(1f, androidx.compose.animation.core.tween(700), label = "evIn")
    val k = 0.5f + 0.5f * sin(t * 3f)
    val left = e.optLong("ends") - now
    val urgent = left in 1..3_600_000
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val frame = remember { UiArt.image(ctx, "event_frame") }
    val glow = remember { UiArt.image(ctx, "event_frame_glow") }
    Box(modifier.graphicsLayer { translationY = (1f - enter) * -60f * density; alpha = enter }
        .clip(RoundedCornerShape(3.dp)).clickable { onClick() }) {
        // zemin: afiş görseli (yavaş kayan), etkinlik rengi geçişi, geçen ışık, kıvılcımlar
        Box(Modifier.matchParentSize().artCover(info.art, 0.4f + 0.2f * sin(t * 0.25f), 0.42f))
        Canvas(Modifier.matchParentSize()) {
            val w = size.width; val h = size.height
            drawRect(Brush.horizontalGradient(listOf(info.color.copy(alpha = 0.45f + 0.2f * k), Color(0x9015140F), info.color.copy(alpha = 0.3f))))
            val u = ((t * 0.3f) % 1.6f) * (w + 120f) - 60f
            drawRect(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.28f), Color.Transparent), Offset(u - 50f, 0f), Offset(u + 10f, h)))
            for (i in 0 until 14) {
                val x = ((i * 37 + 11) % 100) / 100f * w
                val p = (t * (0.5f + (i % 4) * 0.15f) + i * 0.27f) % 1f
                val sz = 2.5f + (i % 3)
                drawRect(info.color.copy(alpha = (1f - p) * 0.9f), Offset(x + sin(t * 2f + i) * 4f, h * (1f - p)), Size(sz, sz))
            }
            if (frame != null) {
                // V13 kurukafa köşeli demir çerçeve + etkinlik rengine boyanmış nabız gibi parlayan dış hat
                val dst = androidx.compose.ui.unit.IntSize(w.toInt(), h.toInt())
                if (glow != null) drawImage(glow, dstSize = dst, alpha = 0.35f + 0.55f * k,
                    colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(info.color, androidx.compose.ui.graphics.BlendMode.Modulate),
                    blendMode = androidx.compose.ui.graphics.BlendMode.Plus)
                drawImage(frame, dstSize = dst, filterQuality = androidx.compose.ui.graphics.FilterQuality.None)
            } else {
                val bw = 2.dp.toPx()
                drawRect(info.color.copy(alpha = 0.55f + 0.45f * k), style = androidx.compose.ui.graphics.drawscope.Stroke(bw))
                // köşe perçinleri
                for ((cx, cy) in listOf(4f to 4f, w - 4f to 4f, 4f to h - 4f, w - 4f to h - 4f)) drawRect(Color(0xFFE8D8A0), Offset(cx - 2f, cy - 2f), Size(4f, 4f))
            }
        }
        Row(Modifier.padding(horizontal = if (frame != null) 22.dp else 12.dp, vertical = if (frame != null) 9.dp else 5.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.graphicsLayer { translationY = -kotlin.math.abs(sin(t * 4f)) * 3f * density; rotationZ = sin(t * 2f) * 6f }) {
                Icon(info.icon, 18.dp, Color.White)
            }
            Spacer(Modifier.width(6.dp))
            Column {
                PT(e.optString("title"), 14.sp, Color.White, outline = true)
                PT("Etkinlik · Dokun", 9.sp, Color(0xCCFFFFFF))
            }
            Spacer(Modifier.width(10.dp))
            val blink = if (urgent) (sin(t * 8f) > 0f) else true
            Row(Modifier.clip(RoundedCornerShape(2.dp)).background(Color(0xA0000000)).padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon("clock", 12.dp, if (urgent) Px.Hard else Px.Clan)
                Spacer(Modifier.width(4.dp))
                PT(fmtLeft(left), 12.sp, if (urgent && blink) Color(0xFFFF5040) else Px.Clan)
            }
        }
    }
}

@Composable
fun EventDialog(close: () -> Unit) {
    var b by remember { mutableStateOf<JSONObject?>(null) }
    var err by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { Account.eventBoard { r -> r.onSuccess { b = it }.onFailure { err = it.message ?: "Bağlantı Yok" } } }
    EventView(b, err, Pass.now(), close, Events.current)
}

@Composable
internal fun EventView(b: JSONObject?, err: String, now: Long, close: () -> Unit, next: JSONObject = JSONObject()) {
    val t = rememberTime()
    Box(Modifier.fillMaxSize().background(Color(0xF00A0806)).clickable(remember { MutableInteractionSource() }, null) {}) {
        if (b != null && !b.optBoolean("active") && next.optLong("next_starts") > now) {
            NextEvent(next, now, t, close)
            return@Box
        }
        if (b == null || !b.optBoolean("active")) {
            Column(Modifier.fillMaxSize().padding(14.dp)) {
                CloseButton(40.dp) { close() }
                Spacer(Modifier.height(30.dp))
                PT(if (b == null) err.ifEmpty { "Yükleniyor…" } else "Şu An Etkinlik Yok. Yeni Etkinlik Başlayınca Bildirim Alırsın.", 16.sp, Px.Sub, maxLines = 2)
            }
            return@Box
        }
        val info = EVENT_INFO[b.optString("kind")] ?: EVENT_INFO.values.first()
        // tema: V10 etkinlik afişi tam ekran (karartılmış), etkinlik renginde geçiş + yükselen kıvılcımlar
        SceneBackground(info.art, t, dim = 0.62f)
        Canvas(Modifier.fillMaxSize()) {
            drawRect(Brush.verticalGradient(listOf(info.color.copy(alpha = 0.25f), Color(0xC00A0806)), 0f, size.height * 0.8f))
            for (i in 0 until 36) {
                val x = ((i * 71) % 100) / 100f * size.width
                val y = size.height * (1f - ((t * (0.04f + (i % 5) * 0.01f) + i * 0.19f) % 1f))
                drawRect(info.color.copy(alpha = 0.35f + 0.3f * sin(t * 2f + i)), Offset(x, y), Size(4f, 4f))
            }
        }
        Row(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // sol: başlık, süre, puanım, kurallar, ödüller
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CloseButton(40.dp) { close() }
                    Spacer(Modifier.width(10.dp))
                    Icon(info.icon, 30.dp, info.color)
                    Spacer(Modifier.width(8.dp))
                    PT(b.optString("title"), 26.sp, info.color, outline = true)
                }
                PT("Bitimine: ${fmtLeft(b.optLong("ends") - now)}", 14.sp, Px.Clan)
                Spacer(Modifier.height(4.dp))
                // etkinlik afişi (V10 çizim)
                Box(Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(3.dp)).artCover(info.art)
                    .border(2.dp, info.color.copy(alpha = 0.7f), RoundedCornerShape(3.dp)))
                Spacer(Modifier.height(4.dp))
                PT(info.story, 12.sp, Px.Text, maxLines = 3)
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(3.dp)).background(Color(0xCC15140F)).padding(8.dp)) {
                    Column {
                        PT("Puan Kuralı", 12.sp, Px.Sub)
                        PT(info.rule, 13.sp, Color.White, maxLines = 3)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(3.dp)).background(Brush.horizontalGradient(listOf(info.color.copy(alpha = 0.4f), Color(0xCC15140F))))
                    .padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    val rk = if (b.isNull("my_rank")) 0 else b.optInt("my_rank")
                    if (rk in 1..3) RankMedal(rk, 40.dp) else Icon("star", 26.dp, Px.Clan)
                    Spacer(Modifier.width(8.dp))
                    Column {
                        PT("Puanın: ${fmtL(b.optLong("my_score"))}", 16.sp, Color.White)
                        val next = b.optJSONArray("goals").objs().firstOrNull { !it.optBoolean("done") }
                        PT(when {
                            next != null -> "Sıradaki Hedefe: ${fmtL(next.optLong("score") - b.optLong("my_score"))}"
                            b.has("goals") -> "Bütün Hedefler Tamam!"
                            rk > 0 -> "Sıran: #$rk"
                            else -> "Henüz Puanın Yok"
                        }, 12.sp, Px.Clan)
                    }
                }
                Spacer(Modifier.height(8.dp))
                PT("Ödüller", 15.sp, Px.Orange)
                val title = b.optString("title")
                if (b.has("goals")) {
                    PT("Hedefe ulaşınca ödülün hemen postana gelir. Yüzük, kolye ve silah 30 gün kullanılır; son üç hedef 30 günlük unvan da verir.", 11.sp, Px.Sub, maxLines = 3)
                    return@Column
                }
                RewardLine(1, "ev_${info.prefix}_ring", "$title Kralı Yüzüğü", "+1.000 Elmas · 30 Gün")
                RewardLine(2, "ev_${info.prefix}_neck", "$title Şampiyonu Kolyesi", "+700 Elmas · 30 Gün")
                RewardLine(3, "ev_${info.prefix}_weapon", EVENT_WEAPON[info.prefix] ?: "$title Silahı", "+500 Elmas · 30 Gün")
                PT("İlk 3 Ayrıca 30 Gün Takabileceği Etkinlik Unvanı Alır ($title Kralı / Şampiyonu / Savaşçısı).", 11.sp, Px.Sub, maxLines = 2)
                RewardLine(10, "titan_shard", "İlk 10", "300 Elmas · Titan Parçası ×5 · Güç İksiri ×5 · İlk Yardım ×10")
                RewardLine(100, "medkit", "İlk 100", "100 Elmas · İlk Yardım ×5")
                PT("Ödüller etkinlik bitince postana gelir. Hile ile kazanılan puanlar silinir.", 10.sp, Px.Sub, maxLines = 2)
            }
            // sağ: ilk 100
            Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(Color(0xCC15140F)).padding(8.dp)) {
                if (b.has("goals")) { EventGoals(b, info); return@Column }
                PT("İlk 100", 16.sp, Px.Orange)
                Spacer(Modifier.height(4.dp))
                val top = b.optJSONArray("top").objs()
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (top.isEmpty()) PT("Henüz Puan Alan Yok. İlk Sen Ol!", 13.sp, Px.Sub)
                    top.forEachIndexed { i, o ->
                        val rk = i + 1
                        val me = o.optLong("id") == Account.id.value
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(2.dp))
                            .background(when { me -> Color(0x5545E04F); rk <= 3 -> rankColor(rk).copy(alpha = 0.2f); i % 2 == 0 -> Px.Row; else -> Color.Transparent })
                            .padding(horizontal = 6.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            RankMedal(rk, if (rk <= 3) 34.dp else 28.dp)
                            Spacer(Modifier.width(6.dp))
                            PT(o.optString("name"), 14.sp, if (rk <= 3) rankColor(rk) else Px.Text, Modifier.weight(1f), raw = true)
                            PT(fmtL(o.optLong("score")), 14.sp, Px.Clan)
                        }
                    }
                }
            }
        }
    }
}

/** Tek oyunculu etkinlik: beş puan hedefi, kolaydan zora; her satırda ödül ve ilerleme */
@Composable
private fun EventGoals(b: JSONObject, info: EventInfo) {
    val title = b.optString("title"); val my = b.optLong("my_score")
    PT("Hedefler", 16.sp, Px.Orange)
    Spacer(Modifier.height(4.dp))
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        var from = 0L
        for (g in b.optJSONArray("goals").objs()) {
            val goal = g.optLong("score"); val done = g.optBoolean("done"); val rk = g.optInt("rank")
            val (item, name, sub) = when (rk) {
                1 -> Triple("ev_${info.prefix}_ring", "$title Kralı Yüzüğü", "+1.000 Elmas · 30 Gün")
                2 -> Triple("ev_${info.prefix}_neck", "$title Şampiyonu Kolyesi", "+700 Elmas · 30 Gün")
                3 -> Triple("ev_${info.prefix}_weapon", EVENT_WEAPON[info.prefix] ?: "$title Silahı", "+500 Elmas · 30 Gün")
                10 -> Triple("titan_shard", "Avcı Sandığı", "300 Elmas · Titan Parçası ×5 · Güç İksiri ×5 · İlk Yardım ×10")
                else -> Triple("medkit", "İlk Adım", "100 Elmas · İlk Yardım ×5")
            }
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(3.dp)).background(if (done) Color(0x5545E04F) else Px.Row).padding(6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(42.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x66000000))) { ItemArt(item, Modifier.fillMaxSize()) }
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PT(name, 13.sp, if (rk <= 3) rankColor(rk) else Px.Text, Modifier.weight(1f), fit = true)
                        if (done) Icon("check", 16.dp, Px.Name) else PT(fmtL(goal), 13.sp, Px.Clan)
                    }
                    PT(sub, 10.sp, Px.Sub, maxLines = 2)
                    if (!done) {
                        Spacer(Modifier.height(3.dp))
                        PxBar(((my - from).toFloat() / (goal - from).coerceAtLeast(1)).coerceIn(0f, 1f), info.color, Modifier.fillMaxWidth(), 7.dp)
                    }
                }
            }
            from = goal
        }
    }
}

@Composable
private fun RewardLine(rank: Int, item: String, name: String, sub: String, onClick: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable { onClick() } else Modifier).padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (rank <= 3) RankMedal(rank, 34.dp) else Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) { PT(if (rank == 10) "4-10" else "11-100", 10.sp, Px.Sub) }
        Spacer(Modifier.width(4.dp))
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x66000000))) { ItemArt(item, Modifier.fillMaxSize()) }
        Spacer(Modifier.width(6.dp))
        Column {
            PT(name, 13.sp, if (rank <= 3) rankColor(rank) else Px.Text)
            PT(sub, 10.sp, Px.Sub, maxLines = 2)
        }
    }
}

/** Süren etkinlik yokken: takvimdeki sıradaki etkinlik ve başlamasına kalan süre. */
@Composable
private fun NextEvent(n: JSONObject, now: Long, t: Float, close: () -> Unit) {
    val info = EVENT_INFO[n.optString("next_kind")] ?: EVENT_INFO.values.first()
    SceneBackground(info.art, t, dim = 0.5f)
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(listOf(Color(0x660A0806), Color(0xE00A0806)), 0f, size.height))
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth()) { CloseButton(40.dp) { close() } }
        Spacer(Modifier.weight(1f))
        PT("Sıradaki Etkinlik", 14.sp, Px.Sub)
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(info.icon, 34.dp, info.color)
            Spacer(Modifier.width(10.dp))
            PT(n.optString("next_title"), 30.sp, info.color, outline = true)
        }
        Spacer(Modifier.height(6.dp))
        PT(info.story, 13.sp, Px.Text, maxLines = 2)
        Spacer(Modifier.height(12.dp))
        Box(Modifier.clip(RoundedCornerShape(3.dp)).background(Color(0xCC15140F)).border(2.dp, info.color.copy(alpha = 0.7f), RoundedCornerShape(3.dp))
            .padding(horizontal = 18.dp, vertical = 10.dp)) {
            PT("Başlamasına: ${fmtLeft(n.optLong("next_starts") - now)}", 18.sp, Px.Clan)
        }
        Spacer(Modifier.height(10.dp))
        PT("Etkinlik başlayınca postana haber gelir.", 12.sp, Px.Sub)
        Spacer(Modifier.weight(1f))
    }
}
