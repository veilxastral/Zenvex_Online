package com.zenvex.online.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.zenvex.online.game.Account
import com.zenvex.online.game.Depot
import com.zenvex.online.game.GameSession
import com.zenvex.online.game.I18n
import com.zenvex.online.game.Mode
import com.zenvex.online.game.Online
import com.zenvex.online.game.Pass
import com.zenvex.online.game.Support
import com.zenvex.online.net.Backend
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

private val RANKS = listOf("Üye", "Kıdemli Üye", "Yardımcı Lider", "Lider")
private val RANK_COL = listOf(Px.Text, Color(0xFF8CC8FF), Color(0xFFB277FF), Px.Clan)

/** Klan ekranı: klanın yoksa liste/davetler/kurma; varsa sekmeler (genel, üyeler, depo, görevler, güçlendirme, sıralama, kayıt). */
@Composable
fun ClanScreen(close: () -> Unit, inGame: Boolean = false) {
    var tick by remember { mutableIntStateOf(0) }
    val my = Account.clan.value
    var info by remember { mutableStateOf<JSONObject?>(null) }
    var err by remember { mutableStateOf("") }
    LaunchedEffect(tick, my?.id) {
        if (my != null) Account.clanInfo(my.id) { r -> r.onSuccess { info = it }.onFailure { err = it.message ?: "" } }
    }
    PxFrame(if (my != null) my.name else "Klanlar", "people", close, right = {
        if (my != null) info?.let { PT("${it.optString("title")} · Sv ${it.optInt("level")}", 15.sp, Px.Clan) }
    }) {
        if (!Account.loggedIn) { PT("Klanlar İçin Önce Hesap Aç.", 15.sp, Px.Sub); return@PxFrame }
        if (my == null) { NoClanView { Account.refresh(); tick++ }; return@PxFrame }
        val c = info
        if (c == null) { PT(err.ifEmpty { "Yükleniyor…" }, 15.sp, Px.Sub); return@PxFrame }
        ClanView(c, my.rank, inGame) { Account.refresh(); tick++ }
    }
}

@Composable
internal fun NoClanView(changed: () -> Unit) {
    var list by remember { mutableStateOf(Backend.canned("zx_clans")?.let { JSONArray(it) }) }
    var invites by remember { mutableStateOf(JSONArray(Backend.canned("zx_clan_invites") ?: "[]")) }
    var name by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        Account.clans { r -> r.onSuccess { list = it } }
        Account.clanInvites { r -> r.onSuccess { invites = it } }
    }
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PxPanel(Modifier.weight(1f).fillMaxHeight(), pad = 8.dp) {
            PT("Klanlar", 16.sp, Px.Clan)
            Column(Modifier.verticalScroll(rememberScrollState())) {
                val l = list
                if (l == null) PT("Yükleniyor…", 14.sp, Px.Sub)
                else if (l.length() == 0) PT("Henüz Klan Yok. İlkini Sen Kur!", 14.sp, Px.Sub)
                else for (i in 0 until l.length()) ClanRow(l.getJSONObject(i), "Katıl") { id ->
                    Account.joinClan(id) { e -> if (e != null) Toaster.show(e, false) else changed() }
                }
            }
        }
        Column(Modifier.width(320.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PxPanel(Modifier.fillMaxWidth(), pad = 8.dp) {
                PT("Davetler", 16.sp, Px.Clan)
                if (invites.length() == 0) PT("Davet Yok", 13.sp, Px.Sub)
                for (i in 0 until invites.length()) {
                    val o = invites.getJSONObject(i)
                    ClanRow(o, "Kabul Et", sub = "${o.optString("by")} davet etti") { id ->
                        Account.joinClan(id) { e -> if (e != null) Toaster.show(e, false) else changed() }
                    }
                }
            }
            PxPanel(Modifier.fillMaxWidth(), pad = 8.dp) {
                PT("Klan Kur", 16.sp, Px.Clan)
                Spacer(Modifier.height(4.dp))
                Field(name, { name = it.take(20) }, "Klan Adı (3-20)", Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
                PxButton("Klan Kur", Modifier.fillMaxWidth(), height = 42.dp) {
                    Account.createClan(name, 0) { e -> if (e != null) Toaster.show(e, false) else changed() }
                }
                PT("Klan 30 üyeyle başlar, 9. seviyede 50 üyeye çıkar.", 11.sp, Px.Sub, maxLines = 2)
            }
        }
    }
}

@Composable
private fun ClanRow(o: JSONObject, action: String, sub: String? = null, onAction: (Long) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).background(Px.Row).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
        ClanEmblem(o.optInt("level"), o.optInt("top"), 42.dp)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            PT(o.optString("name"), 16.sp, Px.Clan, raw = true)
            PT(sub ?: "${o.optString("title")} · Sv ${o.optInt("level")} · ${o.optInt("members")}/${o.optInt("cap", 30)}", 11.sp, Px.Sub)
        }
        PxButton(action, height = 34.dp, size = 13.sp) { onAction(o.optLong("id")) }
    }
}

/** Klan seviye görsellerinde kalkanın yeri (görsel pikseli): merkez x, merkez y, kalkan genişliği (kanat ve kurdele hariç) */
private val CLAN_SHIELD = arrayOf(
    floatArrayOf(48f, 52f, 96f), floatArrayOf(48f, 52f, 96f), floatArrayOf(48f, 64f, 92f), floatArrayOf(66f, 50f, 82f),
    floatArrayOf(94f, 74f, 102f), floatArrayOf(96f, 86f, 103f), floatArrayOf(95f, 86f, 100f), floatArrayOf(114f, 72f, 68f),
    floatArrayOf(114f, 82f, 68f),
)

/**
 * Klan arması: V10 seviye kalkanı (1 tahta … 9 alevli altın). Görsellerin boyu çok farklı (kanatlı, kurdeleli) olduğundan
 * her seviyede **kalkan** aynı boyda ve kutunun ortasında çizilir; kanat ve süsler yanlara taşar (kutu [size] yüksekliğinde,
 * 1,6 katı genişliğinde). Seviye rakamı kalkanın ortasında, her seviyede aynı boyda; ilk 3 klanın rakamı renkli.
 */
@Composable
fun ClanEmblem(level: Int, top: Int, size: androidx.compose.ui.unit.Dp = 38.dp, color: Int? = null) {
    val col = when (top) { 1 -> Color(0xFFFFC83A); 2 -> Color(0xFFD8DEE6); 3 -> Color(0xFFCD7F32); else -> Color(0xFF5A5A50) }
    val lv = level.coerceIn(1, 9)
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val img = remember(lv) { UiArt.image(ctx, "clan_$lv") }
    if (img != null) {
        Box(Modifier.width(size * 1.6f).height(size), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val (sx, sy, sw) = CLAN_SHIELD[lv - 1].let { Triple(it[0], it[1], it[2]) }
                val h = this.size.height
                // kalkan kutu yüksekliğinin %72'si genişlikte; çok geniş görseller kutunun 2 katını aşmaz
                val k = minOf(h * 0.72f / sw, this.size.width * 1.3f / img.width, h * 1.25f / img.height)
                val dw = img.width * k; val dh = img.height * k
                val ox = this.size.width / 2 - sx * k; val oy = h * 0.5f - sy * k
                drawImage(img, IntOffset.Zero, IntSize(img.width, img.height), IntOffset(ox.toInt(), oy.toInt()), IntSize(dw.toInt(), dh.toInt()),
                    filterQuality = if (k < 1f) FilterQuality.Medium else FilterQuality.None)
            }
            if (color != null) Box(Modifier.size(size * 0.3f).clip(CircleShape).background(Color(color or 0xFF000000.toInt()).copy(alpha = 0.85f)))
            PT("$level", (size.value * 0.34f).coerceAtLeast(11f).sp, if (top in 1..3) col else Color.White, outline = true)
        }
        return
    }
    Box(Modifier.size(size).clip(CircleShape).background(col).padding(3.dp).clip(CircleShape).background(Color(0xFF201F1C)), contentAlignment = Alignment.Center) {
        PT("$level", (size.value * 0.42f).sp, if (top in 1..3) col else Px.Text)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ClanView(c: JSONObject, myRank: Int, inGame: Boolean, startTab: Int = 0, changed: () -> Unit) {
    var tab by remember { mutableIntStateOf(startTab) }
    val tabs = listOf("Genel", "Üyeler", "Depo", "Görevler", "Güçlendirme", "Kayıt")
    Column(Modifier.fillMaxSize()) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            tabs.forEachIndexed { i, s ->
                Box(Modifier.background(if (i == tab) Px.Panel else Px.PanelDark).clickable { tab = i }.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    PT(s, 15.sp, if (i == tab) Px.Text else Px.Sub)
                }
            }
        }
        Box(Modifier.fillMaxSize().pxPanel().padding(10.dp)) {
            when (tab) {
                0 -> ClanOverview(c, myRank, changed)
                1 -> ClanMembers(c, myRank, changed)
                2 -> ClanDepot(c, myRank, inGame, changed)
                3 -> ClanQuests(c)
                4 -> ClanBoosts(c, myRank, changed)
                else -> Column(Modifier.verticalScroll(rememberScrollState())) {
                    val l = c.optJSONArray("log") ?: JSONArray()
                    val names = remember { allItems().let { a -> (0 until a.length()).associate { k -> a.getJSONArray(k).let { e -> e.getString(0) to e.getString(1) } } } }
                    for (i in 0 until l.length()) Row {
                        PT("•", 13.sp, Px.Sub)
                        Spacer(Modifier.width(6.dp))
                        PT(clanLogText(l.getJSONObject(i).optString("text"), names), 13.sp, Px.Text, maxLines = 2)
                    }
                }
            }
        }
    }
}

private val LOG_ITEM = Regex("(\\d+)× ([a-z0-9_]+)")

/** Sunucu kaydı eşyayı kimliğiyle yazar ("30× wood"): oyuncuya adı gösterilir. */
internal fun clanLogText(s: String, names: Map<String, String>): String =
    LOG_ITEM.replace(s) { m -> "${m.groupValues[1]}× ${if (m.groupValues[2] == "coin") "Altın" else names[m.groupValues[2]] ?: m.groupValues[2]}" }

@Composable
private fun ClanOverview(c: JSONObject, myRank: Int, changed: () -> Unit) {
    var motto by remember { mutableStateOf(c.optString("motto")) }
    var confirm by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ClanEmblem(c.optInt("level"), c.optInt("top"), 72.dp, c.optInt("color").takeIf { c.has("color") })
                Spacer(Modifier.width(12.dp))
                Column {
                    PT(c.optString("name"), 24.sp, Px.Clan, outline = true, raw = true)
                    PT("${c.optString("title")} · Seviye ${c.optInt("level")} / 9", 15.sp, Px.Text)
                    if (c.optInt("top") in 1..3) PT("Genel Sıralama #${c.optInt("top")}", 12.sp, Px.Orange)
                }
            }
            Spacer(Modifier.height(10.dp))
            val prev = c.optLong("prev"); val need = c.optLong("need"); val xp = c.optLong("xp")
            PxBar(if (c.optInt("level") >= 9) 1f else ((xp - prev).toFloat() / (need - prev).coerceAtLeast(1)), Px.Clan, Modifier.fillMaxWidth(), 14.dp)
            PT(if (c.optInt("level") >= 9) "En Yüksek Seviye" else "${fmt(xp.toInt())} / ${fmt(need.toInt())} Klan XP", 12.sp, Px.Sub)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                PT("Üye ${c.optInt("member_count")}/${c.optInt("cap")}", 15.sp, fit = true)
                PT("Bu Hafta ${fmt(c.optLong("week_xp").toInt())} XP", 15.sp, Px.Level, fit = true)
                PT("Depo ${fmt(c.optLong("gold").toInt())} Altın", 15.sp, Px.Clan, fit = true)
            }
            Spacer(Modifier.height(10.dp))
            PT("Seviye atlayınca tüm üyelere hesaba bağlı elmas ödülü gelir. Her hafta ilk 10 klanın en aktif 10 üyesine altın ve elmas verilir.",
                12.sp, Px.Sub, maxLines = 3)
        }
        Column(Modifier.width(300.dp)) {
            PT("Slogan", 14.sp, Px.Clan)
            if (myRank >= 3) {
                Field(motto, { motto = it.take(80) }, "Klan Sloganı", Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
                var officer by remember { mutableStateOf(c.optBoolean("officer_send")) }
                Row(Modifier.clickable { officer = !officer }, verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(20.dp).background(if (officer) Px.Green else Px.Dark))
                    Spacer(Modifier.width(6.dp))
                    PT("Yardımcı Liderler Depodan Gönderebilsin", 12.sp, maxLines = 2)
                }
                Spacer(Modifier.height(6.dp))
                PxButton("Kaydet", Modifier.fillMaxWidth(), height = 38.dp, size = 14.sp) {
                    Account.clanSettings(officer, motto) { r -> r.onSuccess { Toaster.show(it) }.onFailure { Toaster.show(it.message ?: "", false) }; changed() }
                }
            } else PT(c.optString("motto").ifEmpty { "—" }, 14.sp, maxLines = 3)
            Spacer(Modifier.weight(1f))
            PxButton("Klandan Ayrıl", Modifier.fillMaxWidth(), Px.Red, height = 38.dp, size = 14.sp) { confirm = true }
        }
    }
    if (confirm) PxDialog("Klandan Ayrıl?", { confirm = false }) {
        PT(if (myRank >= 3) "Liderlik en yüksek rütbeli üyeye geçer." else "Klan katkın klanda kalır.", 14.sp, Px.Text, maxLines = 2)
        Spacer(Modifier.height(10.dp))
        PxButton("Ayrıl", Modifier.fillMaxWidth(), Px.Red, height = 40.dp) {
            Account.leaveClan { e -> if (e != null) Toaster.show(e, false) else changed() }; confirm = false
        }
    }
}

@Composable
private fun ClanMembers(c: JSONObject, myRank: Int, changed: () -> Unit) {
    var invite by remember { mutableStateOf("") }
    var pick by remember { mutableStateOf<JSONObject?>(null) }
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            val m = c.optJSONArray("members") ?: JSONArray()
            for (i in 0 until m.length()) {
                val o = m.getJSONObject(i)
                val r = o.optInt("rank")
                Row(Modifier.fillMaxWidth().background(if (i % 2 == 0) Px.Row else Color.Transparent).clickable { pick = o }.padding(6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    ProfileAvatar(o.optInt("avatar"), "", 34.dp, account = o.optLong("id", -1))
                    Spacer(Modifier.width(6.dp))
                    Box(Modifier.size(9.dp).clip(CircleShape).background(if (o.optBoolean("online")) Px.Name else Px.Sub))
                    Spacer(Modifier.width(6.dp))
                    Column(Modifier.weight(1f)) {
                        PT(o.optString("name"), 15.sp, raw = true)
                        PT(RANKS.getOrElse(r) { "" } + if (!o.isNull("muted_until") && o.optString("muted_until").isNotEmpty()) " · Susturuldu" else "", 11.sp, RANK_COL.getOrElse(r) { Px.Text })
                    }
                    PT("Sv ${o.optInt("level")}", 13.sp, Px.Level)
                    Spacer(Modifier.width(10.dp))
                    PT("${fmt(o.optLong("week_xp").toInt())} XP", 12.sp, Px.Sub)
                }
            }
        }
        Column(Modifier.width(280.dp)) {
            if (myRank >= 1) {
                PT("Oyuncu Davet Et", 14.sp, Px.Clan)
                Field(invite, { invite = it.take(16) }, "Oyuncu Adı", Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
                PxButton("Davet Gönder", Modifier.fillMaxWidth(), Px.Blue, height = 38.dp, size = 14.sp) {
                    Account.clanInvite(invite) { r -> r.onSuccess { Toaster.show(it); invite = "" }.onFailure { Toaster.show(it.message ?: "", false) } }
                }
            }
            Spacer(Modifier.height(10.dp))
            PT("Yetkiler", 14.sp, Px.Clan)
            PT("Kıdemli Üye: Davet, Üyeleri Susturma\nYardımcı Lider: Kıdemli Atama, Atma, İzinle Depodan Gönderme\nLider: Her Şey", 11.sp, Px.Sub, maxLines = 6)
        }
    }
    pick?.let { o -> MemberActions(o, myRank, { pick = null }, changed) }
}

@Composable
private fun MemberActions(o: JSONObject, myRank: Int, close: () -> Unit, changed: () -> Unit) {
    val r = o.optInt("rank"); val id = o.optLong("id")
    val res: (Result<String>) -> Unit = { x -> x.onSuccess { Toaster.show(it) }.onFailure { Toaster.show(it.message ?: "", false) }; close(); changed() }
    PxDialog(o.optString("name"), close) {
        PT(RANKS.getOrElse(r) { "" } + " · Sv ${o.optInt("level")}", 14.sp, RANK_COL.getOrElse(r) { Px.Text })
        Spacer(Modifier.height(8.dp))
        if (id == Account.id.value) { PT("Bu Sensin.", 14.sp, Px.Sub); return@PxDialog }
        if (myRank >= 1 && r < myRank && (myRank > 1 || r == 0)) {
            PT("Sohbette Sustur", 13.sp, Px.Clan)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for ((label, min) in listOf("5 Dk" to 5, "1 Sa" to 60, "6 Sa" to 360, "24 Sa" to 1440, "Kaldır" to 0))
                    PxButton(label, height = 34.dp, size = 12.sp, color = if (min == 0) Px.Dark else Px.Blue) { Account.clanMute(id, min, res) }
            }
            Spacer(Modifier.height(8.dp))
        }
        if (myRank >= 2 && r < myRank) {
            PT("Rütbe", 13.sp, Px.Clan)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val allowed = if (myRank >= 3) listOf(0, 1, 2, 3) else listOf(0, 1)
                for (k in allowed) PxButton(if (k == 3) "Liderliği Devret" else RANKS[k], height = 34.dp, size = 12.sp,
                    color = if (k == r) Px.Green else Px.Dark) { Account.clanRank(id, k, res) }
            }
            Spacer(Modifier.height(8.dp))
            PxButton("Klandan At", Modifier.fillMaxWidth(), Px.Red, height = 38.dp, size = 14.sp) { Account.clanKick(id, res) }
        }
        if (myRank < 1 || r >= myRank) PT("Bu Üye Üzerinde Yetkin Yok.", 13.sp, Px.Sub)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ClanDepot(c: JSONObject, myRank: Int, inGame: Boolean, changed: () -> Unit) {
    var send by remember { mutableStateOf<JSONObject?>(null) }
    var goldIn by remember { mutableStateOf("") }
    val canSend = myRank >= 3 || (myRank >= 2 && c.optBoolean("officer_send"))
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon("coin", 22.dp, Px.Clan); PT("  ${fmt(c.optLong("gold").toInt())} Altın", 18.sp, Px.Clan)
            }
            Spacer(Modifier.height(6.dp))
            FlowRow(Modifier.verticalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val d = c.optJSONArray("depot") ?: JSONArray()
                if (d.length() == 0) PT("Depo Boş", 14.sp, Px.Sub)
                for (i in 0 until d.length()) {
                    val o = d.getJSONObject(i)
                    PxSlot(JSONObject().put("id", o.optString("id")).put("count", o.optInt("n")), 58.dp,
                        modifier = Modifier.clickable { if (canSend) send = o else Toaster.show("Depodan Göndermeye Yetkin Yok", false) })
                }
            }
        }
        Column(Modifier.width(300.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (myRank >= 3) {
                PT("Depoya Altın Yatır (Yalnız Lider)", 13.sp, Px.Clan)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Field(goldIn, { goldIn = it.filter(Char::isDigit).take(7) }, "Altın", Modifier.weight(1f))
                    Spacer(Modifier.width(6.dp))
                    PxButton("Yatır", height = 44.dp, size = 14.sp) {
                        val n = goldIn.toIntOrNull() ?: 0
                        if (!inGame) { Toaster.show("Altın Oyun İçinden Yatırılır", false); return@PxButton }
                        val have = GameSession.ui("profile").optInt("gold")
                        if (n <= 0 || n > have) { Toaster.show("Yetersiz Altın", false); return@PxButton }
                        Depot.put("coin", n) { ok ->
                            if (ok) { Toaster.show("Depoya eklendi"); goldIn = "" }
                            changed()
                        }
                    }
                }
            }
            if (inGame) {
                PT("Çantandan Depoya Bırak", 13.sp, Px.Clan)
                DepositPicker(changed)
            } else PT("Eşya bırakmak için oyuna gir.", 12.sp, Px.Sub)
        }
    }
    send?.let { o -> DepotSend(c, o, { send = null }, changed) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DepositPicker(changed: () -> Unit) {
    var tick by remember { mutableIntStateOf(0) }
    val inv = remember(tick) { GameSession.ui("inventory").optJSONArray("slots") ?: JSONArray() }
    FlowRow(Modifier.verticalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (i in 0 until inv.length()) {
            val s = inv.optJSONObject(i) ?: continue
            PxSlot(s, 46.dp, modifier = Modifier.clickable {
                val id = s.optString("id"); val n = s.optInt("count")
                Depot.put(id, n, if (s.has("dur_raw")) i else -1) { ok ->
                    if (ok) Toaster.show("$n× ${s.optString("name")} Depoya Bırakıldı")
                    tick++; changed()
                }
            })
        }
    }
}

@Composable
internal fun DepotSend(c: JSONObject, item: JSONObject, close: () -> Unit, changed: () -> Unit) {
    var to by remember { mutableStateOf<JSONObject?>(null) }
    // V15 (R3): bir eşyadan tek seferde en çok 50 (sunucu da denetler); altında depodaki kadar
    val max = item.optInt("n").coerceIn(1, 50)
    var n by remember { mutableIntStateOf(1) }
    var note by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    PxDialog("Depodan Gönder", close, 600.dp) {
        // küçük ekranda (360 dp) da tamamı görünür: sabit yükseklik 176 dp, kaydırma çubuğu yok; klavye açılınca
        // pencere kayar (Dim imePadding) ve Gönder tuşu görünür kalır
        Row(Modifier.fillMaxWidth().height(176.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // sol: eşya, miktar, açıklama
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PxSlot(JSONObject().put("id", item.optString("id")).put("count", item.optInt("n")), 46.dp)
                    Spacer(Modifier.width(8.dp))
                    Column {
                        PT(item.optString("name").ifEmpty { item.optString("id") }, 14.sp, Px.Text, maxLines = 1)
                        PT("Depoda ${item.optInt("n")} · En Çok $max", 11.sp, Px.Sub, maxLines = 1)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PxIcon("minus", size = 36.dp) { if (n > 1) n-- }
                    PT("$n", 20.sp, Px.Text, Modifier.width(56.dp).padding(start = 12.dp), outline = true, maxLines = 1)
                    PxIcon("plus", size = 36.dp) { if (n < max) n++ }
                    Spacer(Modifier.width(6.dp))
                    PxButton("+10", color = Px.Dark, height = 34.dp, size = 12.sp) { n = (n + 10).coerceAtMost(max) }
                    Spacer(Modifier.width(4.dp))
                    PxButton("Tümü", color = if (n == max) Px.Blue else Px.Dark, height = 34.dp, size = 12.sp) { n = max }
                }
                Field(note, { note = it.take(120) }, "Açıklama (İsteğe Bağlı)", Modifier.fillMaxWidth())
            }
            // sağ: üye seçimi
            Column(Modifier.width(200.dp).fillMaxHeight().pxPanel(Px.PanelDark).padding(4.dp)) {
                PT("Kime?", 13.sp, Px.Clan)
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    val m = c.optJSONArray("members") ?: JSONArray()
                    for (i in 0 until m.length()) {
                        val o = m.getJSONObject(i)
                        val on = to?.optLong("id") == o.optLong("id")
                        Row(Modifier.fillMaxWidth().heightIn(min = 40.dp).background(if (on) Color(0x553A6AB0) else Color.Transparent)
                            .clickable { to = o }.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            PT(o.optString("name"), 14.sp, if (on) Px.Text else Px.Sub, Modifier.weight(1f), raw = true)
                            if (on) Icon("check", 16.dp, Px.Name)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        val who = to
        PxButton(if (who == null) "Önce Üye Seç" else "${who.optString("name")} Adlı Üyeye $n Adet Gönder", Modifier.fillMaxWidth(), icon = "mail",
            height = 42.dp, size = 14.sp, enabled = who != null && !busy) {
            busy = true
            Account.clanSend(who!!.optLong("id"), item.optString("id"), n, note) { r ->
                busy = false
                r.onSuccess { Toaster.show("$n× ${item.optString("name").ifEmpty { item.optString("id") }} postayla gönderildi") }
                    .onFailure { Toaster.show(it.message ?: "", false) }
                close(); changed()
            }
        }
    }
}

@Composable
private fun ClanQuests(c: JSONObject) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PT("Haftalık Klan Görevleri (Pazartesi Yenilenir)", 15.sp, Px.Clan)
        val q = c.optJSONArray("quests") ?: JSONArray()
        for (i in 0 until q.length()) {
            val o = q.getJSONObject(i)
            val done = o.optLong("n") >= o.optLong("goal")
            Column(Modifier.fillMaxWidth().pxPanel(if (done) Color(0xF0243A20) else Px.PanelDark).padding(10.dp)) {
                Row { PT(o.optString("title"), 15.sp, if (done) Px.Name else Px.Text, Modifier.weight(1f)); PT(o.optString("reward"), 12.sp, Px.Clan) }
                PxBar(o.optLong("n").toFloat() / o.optLong("goal").coerceAtLeast(1), if (done) Px.GreenHi else Px.Orange, Modifier.fillMaxWidth().padding(vertical = 4.dp), 10.dp)
                PT("${fmt(o.optLong("n").toInt())} / ${fmt(o.optLong("goal").toInt())}", 11.sp, Px.Sub)
            }
        }
    }
}

@Composable
private fun ClanBoosts(c: JSONObject, myRank: Int, changed: () -> Unit) {
    val b = c.optJSONObject("boosts") ?: JSONObject()
    val maxLv = minOf(c.optInt("level"), 5)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PT("Güçlendirmeleri yalnız lider depodaki altınla alır. Seviye sınırı: klan seviyesi (en çok 5).", 12.sp, Px.Sub, maxLines = 2)
        for ((k, name, per) in listOf(Triple("dmg", "Hasar", "%2"), Triple("xp", "Tecrübe", "%3"), Triple("speed", "Hız", "%2"))) {
            val lv = b.optInt(k)
            Row(Modifier.fillMaxWidth().pxPanel(Px.PanelDark).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(when (k) { "dmg" -> "sword"; "xp" -> "star"; else -> "bolt" }, 26.dp, Px.Clan)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    PT("$name Güçlendirmesi · Sv $lv / 5", 16.sp)
                    PT("Seviye Başı $per · Şu An +%${lv * per.drop(1).toInt()}", 12.sp, Px.Sub)
                }
                if (myRank >= 3 && lv < 5) PxButton(if (lv < maxLv) "${fmt(3000 * (lv + 1))} Altın" else "Klan Sv ${lv + 1}", height = 38.dp, size = 13.sp,
                    enabled = lv < maxLv) {
                    Account.clanBoost(k) { r -> r.onSuccess { Toaster.show("$name Güçlendirildi") }.onFailure { Toaster.show(it.message ?: "", false) }; changed() }
                }
            }
        }
    }
}

@Composable
fun ClanRanking() {
    var kind by remember { mutableIntStateOf(0) }
    var list by remember { mutableStateOf<JSONArray?>(null) }
    LaunchedEffect(kind) { list = null; Account.clanRanking(if (kind == 0) "week" else "total") { r -> r.onSuccess { list = it } } }
    Column {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PxButton("Haftalık", height = 34.dp, size = 13.sp, color = if (kind == 0) Px.Green else Px.Dark) { kind = 0 }
            PxButton("Genel", height = 34.dp, size = 13.sp, color = if (kind == 1) Px.Green else Px.Dark) { kind = 1 }
            Spacer(Modifier.width(10.dp))
            PT(if (kind == 0) "İlk 10: 10.000 Altın + 100 Elmas → 1.000 Altın + 10 Elmas (En Aktif 10 Üye)" else "Klanların Tüm Zamanlar Sıralaması",
                11.sp, Px.Sub, maxLines = 2)
        }
        Spacer(Modifier.height(4.dp))
        PT("Nasıl Girilir: üyelerin kazandığı tecrübenin %5'i ve klanının tuttuğu her üs (dakikada 15) klana tecrübe yazar. Haftalık sıralama Pazartesi sıfırlanır.",
            11.sp, Px.Sub, maxLines = 2)
        Spacer(Modifier.height(6.dp))
        Column(Modifier.verticalScroll(rememberScrollState())) {
            val l = list
            if (l == null) PT("Yükleniyor…", 14.sp, Px.Sub)
            else if (l.length() == 0) PT("Henüz Sıralama Yok", 14.sp, Px.Sub)
            else for (i in 0 until l.length()) {
                val o = l.getJSONObject(i)
                Row(Modifier.fillMaxWidth().background(if (i % 2 == 0) Px.Row else Color.Transparent).padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    RankMedal(i + 1, if (i < 3) 44.dp else 36.dp)
                    Spacer(Modifier.width(6.dp))
                    ClanEmblem(o.optInt("level"), o.optInt("top"), 42.dp)
                    Spacer(Modifier.width(8.dp))
                    PT(o.optString("name"), 16.sp, if (i < 3) rankColor(i + 1) else Px.Clan, Modifier.weight(1f), raw = true)
                    PT(o.optString("title"), 12.sp, Px.Sub)
                    Spacer(Modifier.width(10.dp))
                    PT("${fmt(o.optLong("xp").toInt())} XP", 13.sp, Px.Level)
                }
            }
        }
    }
}

// =========================================================================== kategoriler
/** Sıralama kategorisi: sunucu anahtarı, sekme adı, simge, ilk 10'a verilen unvan, değer biçimi. */
data class BoardCat(val kind: String, val name: String, val icon: String, val title: String, val art: String? = null, val unit: (Long) -> String)

/** Sıralamaya nasıl girilir (kategori başına kısa not) */
val BOARD_HOW = mapOf(
    "level" to "Karakterinin seviyesi. Görev yap, zombi avla, üret: her şey tecrübe verir.",
    "kills" to "Öldürdüğün her zombi sayılır. Seçkinler ve titanlar da dahil.",
    "pvp" to "PvP bölgelerinde (Donmuş Liman, Cephe Hattı) yendiğin oyuncular.",
    "titan" to "Her 15 dakikada başka bir bölgede uyanan Titan'ı düşürdüğün sayı (son vuruş ya da yakında olmak yeter).",
    "soldiers" to "Cephe Hattı'ndaki devlet ve klan üslerinde indirdiğin askerler.",
    "bases" to "Klanınla birlikte bayrağın dibinde durup ele geçirdiğin üsler.",
    "dog" to "Son vuruşu senin köpeğinin yaptığı zombiler. Köpeğini Eğitmen Jack'te geliştir.",
    "crafted" to "Üretim ekranında ürettiğin her eşya (×5 üretim 5 sayılır).",
    "time" to "Oyunda geçirdiğin toplam süre.",
)

// art: V10 piksel kategori simgesi (Interface); yoksa çizim ikon
val BOARD_CATS = listOf(
    BoardCat("level", "Seviye", "star", "Efsane", "lb_level") { "Sv $it" },
    BoardCat("kills", "Zombi Avı", "skull", "Canavar Avcısı", "lb_kills") { "${fmtL(it)} Zombi" },
    BoardCat("pvp", "Oyuncu Avı", "attack", "Oyuncu Katili", "lb_pvp") { "${fmtL(it)} Oyuncu" },
    BoardCat("titan", "Titan", "flame", "Titan Avcısı", "lb_titan") { "${fmtL(it)} Titan" },
    BoardCat("soldiers", "Asker", "shield", "Savaş Lordu", "lb_soldiers") { "${fmtL(it)} Asker" },
    BoardCat("bases", "Üs Fethi", "map", "Fatih", "lb_bases") { "${fmtL(it)} Üs" },
    BoardCat("dog", "Köpek", "paw", "Sürü Lideri", "lb_dog") { "${fmtL(it)} Av" },
    BoardCat("crafted", "Zanaat", "hammer", "Usta Zanaatkâr", "lb_crafted") { "${fmtL(it)} Üretim" },
    BoardCat("time", "Emektar", "calendar", "Emektar", "lb_time") { "${fmtL(it / 3600)} Saat" },
)

fun fmtL(n: Long): String = com.zenvex.online.game.I18n.num(n)

private val GOLD = Color(0xFFFFC83A)
private val SILVER = Color(0xFFDCE4EE)
private val BRONZE = Color(0xFFE0904A)
fun rankColor(r: Int): Color = when (r) { 1 -> GOLD; 2 -> SILVER; 3 -> BRONZE; else -> Color(0xFF8CC8FF) }

// =========================================================================== madalya
/**
 * Sıra madalyası (tamamen kodla): ilk 3 kurdeleli, kabartmalı, yıldızlı ve parıltılı; 1. dönen ışınlı.
 * 4 ve sonrası sade numara plakası.
 */
@Composable
fun RankMedal(rank: Int, size: Dp = 40.dp) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // V10: 1-2-3 taç/defne/kalkan madalyaları, 4-10 çelik altıgen rozet (numara alt yuvada)
    if (rank in 1..10 && remember { UiArt.image(ctx, "badge_top10") } != null) {
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            if (rank == 1) {
                val t = rememberTime()
                Canvas(Modifier.fillMaxSize()) {
                    val w = this.size.width; val c = Offset(w / 2, w * 0.62f)
                    for (i in 0 until 8) {
                        val a = t * 0.8f + i * PI.toFloat() / 4
                        val p = Path().apply {
                            moveTo(c.x, c.y)
                            lineTo(c.x + cos(a - 0.12f) * w * 0.55f, c.y + sin(a - 0.12f) * w * 0.55f)
                            lineTo(c.x + cos(a + 0.12f) * w * 0.55f, c.y + sin(a + 0.12f) * w * 0.55f)
                            close()
                        }
                        drawPath(p, Brush.radialGradient(listOf(GOLD.copy(alpha = 0.45f), Color.Transparent), c, w * 0.55f))
                    }
                }
            }
            if (rank <= 3) {
                // madalya süzülür ve üstünden ışık geçer
                val mt = rememberTime()
                Box(Modifier.fillMaxSize().graphicsLayer { translationY = sin(mt * 2.4f + rank) * 1.5f * density; compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        val u = ((mt * 0.4f + rank * 0.3f) % 1.5f) * (this.size.width + 60f) - 30f
                        drawRect(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.6f), Color.Transparent), Offset(u - 14f, 0f), Offset(u + 14f, this.size.height)),
                            blendMode = androidx.compose.ui.graphics.BlendMode.SrcAtop)
                    }) { ArtImage("medal_$rank", Modifier.fillMaxSize()) }
            }
            else {
                // yıldızsız çelik altıgen (badge_rank), numara ortada büyük: rozetin dışına taşmaz
                ArtImage(if (remember { UiArt.image(ctx, "badge_rank") } != null) "badge_rank" else "badge_top10", Modifier.fillMaxSize())
                PT("$rank", (size.value * 0.42f).sp, Color(0xFFE8ECF2), outline = true)
            }
        }
        return
    }
    if (rank !in 1..3) {
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            Box(Modifier.size(size * 0.78f).clip(RoundedCornerShape(3.dp)).background(Color(0xFF26251F)).border(2.dp, Color(0xFF4A4A40), RoundedCornerShape(3.dp)),
                contentAlignment = Alignment.Center) { PT("$rank", (size.value * 0.36f).sp, Px.Sub) }
        }
        return
    }
    val t = rememberTime()
    val main = rankColor(rank)
    val dark = when (rank) { 1 -> Color(0xFF9A6A08); 2 -> Color(0xFF7A8696); else -> Color(0xFF7A4418) }
    val ribbon = when (rank) { 1 -> Color(0xFFC8283A); 2 -> Color(0xFF2E5AB8); else -> Color(0xFF2E8A4A) }
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = this.size.width; val cx = w / 2; val cy = w * 0.58f; val r = w * 0.34f
            // ışınlar (yalnız 1.)
            if (rank == 1) for (i in 0 until 8) {
                val a = t * 0.8f + i * PI.toFloat() / 4
                val p = Path().apply {
                    moveTo(cx, cy)
                    lineTo(cx + cos(a - 0.12f) * w * 0.52f, cy + sin(a - 0.12f) * w * 0.52f)
                    lineTo(cx + cos(a + 0.12f) * w * 0.52f, cy + sin(a + 0.12f) * w * 0.52f)
                    close()
                }
                drawPath(p, Brush.radialGradient(listOf(GOLD.copy(alpha = 0.55f), Color.Transparent), Offset(cx, cy), w * 0.52f))
            }
            // kurdele
            val rw = w * 0.16f
            drawPath(Path().apply { moveTo(cx - rw * 1.9f, 0f); lineTo(cx - rw * 0.9f, 0f); lineTo(cx + rw * 0.2f, cy - r * 0.6f); lineTo(cx - rw * 0.8f, cy - r * 0.6f); close() }, ribbon)
            drawPath(Path().apply { moveTo(cx + rw * 1.9f, 0f); lineTo(cx + rw * 0.9f, 0f); lineTo(cx - rw * 0.2f, cy - r * 0.6f); lineTo(cx + rw * 0.8f, cy - r * 0.6f); close() },
                Color(ribbon.red * 0.75f, ribbon.green * 0.75f, ribbon.blue * 0.75f))
            // madalya gövdesi: koyu kenar, metal yüz, iç halka
            drawCircle(Color(0xFF15140F), r + w * 0.04f, Offset(cx, cy))
            drawCircle(Brush.linearGradient(listOf(Color.White, main, dark), Offset(cx - r, cy - r), Offset(cx + r, cy + r)), r, Offset(cx, cy))
            drawCircle(dark, r * 0.78f, Offset(cx, cy), style = Stroke(w * 0.03f))
            // yıldız
            val star = Path()
            for (i in 0 until 10) {
                val a = -PI.toFloat() / 2 + i * PI.toFloat() / 5
                val rr = if (i % 2 == 0) r * 0.58f else r * 0.25f
                val x = cx + cos(a) * rr; val y = cy + sin(a) * rr
                if (i == 0) star.moveTo(x, y) else star.lineTo(x, y)
            }
            star.close()
            drawPath(star, dark.copy(alpha = 0.55f))
            // parıltı: yüzeyde kayan ışık + köşede yanıp sönen kıvılcım
            val sh = ((t * 0.45f + rank * 0.3f) % 1f)
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.7f), Color.Transparent),
                Offset(cx - r + 2 * r * sh, cy - r * 0.4f), r * 0.5f), r * 0.5f, Offset(cx - r + 2 * r * sh, cy - r * 0.4f))
            val k = (sin(t * 4f + rank) * 0.5f + 0.5f)
            val sp = Offset(cx + r * 0.7f, cy - r * 0.75f)
            drawLine(Color.White.copy(alpha = k), Offset(sp.x - w * 0.09f * k, sp.y), Offset(sp.x + w * 0.09f * k, sp.y), w * 0.025f)
            drawLine(Color.White.copy(alpha = k), Offset(sp.x, sp.y - w * 0.09f * k), Offset(sp.x, sp.y + w * 0.09f * k), w * 0.025f)
        }
        PT("$rank", (size.value * 0.3f).sp, Color(0xFF2A1A06), Modifier.padding(top = size * 0.16f))
    }
}

// =========================================================================== unvan
/** Unvan şeridi görseli: dilim uçları ve yazı bandı (kaynak px). Oyun içi isim etiketi de kullanır. */
class Plate(val name: String, val capL: Int, val capR: Int, val barTop: Int, val barBot: Int) {
    companion object {
        private val P = listOf(Plate("plate_1", 139, 141, 17, 46), Plate("plate_2", 129, 111, 12, 41), Plate("plate_3", 55, 65, 15, 45),
            Plate("plate_n", 6, 6, 0, 29))
        fun of(rank: Int) = P[(rank - 1).coerceIn(0, 3)]
    }
}

/**
 * Unvan rozeti. V15: kanatlı şeritler kaldırıldı (dar yerlerde yazıyı eziyordu); ilk 3 ince metal plaka + üstünde
 * parıldayan ✦ işaretleri ve kayan ışık, 4-10 sade çelik şerit. Oyun içi isim etiketi (GameView.drawTitle) ile aynı dil.
 */
@Composable
fun TitleChip(title: JSONObject?, size: Float = 12f) {
    if (title == null || title.optString("name").isEmpty()) return
    val rank = title.optInt("rank")
    val col = rankColor(rank)
    if (rank in 1..3) { SlimTitle(title.optString("name"), rank, size); return }
    val pl = Plate.of(rank)
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val img = remember(pl.name) { UiArt.image(ctx, pl.name) }
    if (img != null) {
        val dens = androidx.compose.ui.platform.LocalDensity.current
        val barH = (size * 1.9f).dp
        val k = barH / (pl.barBot - pl.barTop).toFloat()  // kaynak px → dp
        val tt = if (rank in 1..3) rememberTime() else 0f
        Box(Modifier.height(k * img.height.toFloat())
            // ilk 3: şerit hafifçe süzülür, üstünden ışık geçer (yalnız şeridin piksellerine: SrcAtop)
            .graphicsLayer {
                if (rank in 1..3) { translationY = sin(tt * 2.2f + rank) * 1.5f * density; compositingStrategy = CompositingStrategy.Offscreen }
            }
            .drawBehind {
                drawSlice3(img, 0f, 0f, this.size.width, this.size.height, pl.capL, pl.capR)
                if (rank in 1..3) {
                    val w = this.size.width; val u = ((tt * 0.35f + rank * 0.27f) % 1.4f) * (w + 160f) - 80f
                    drawRect(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.55f), Color.Transparent), Offset(u - 40f, 0f), Offset(u + 40f, this.size.height)),
                        blendMode = androidx.compose.ui.graphics.BlendMode.SrcAtop)
                }
            }
            .padding(start = k * pl.capL.toFloat(), end = k * pl.capR.toFloat(), top = k * pl.barTop.toFloat(),
                bottom = k * (img.height - pl.barBot).toFloat()),
            contentAlignment = Alignment.Center) {
            val glow = 0.5f + 0.5f * sin(tt * 3f)
            Text(I18n.t(title.optString("name")), style = TextStyle(fontFamily = PixelFont, fontFeatureSettings = NO_LIGA, fontSize = size.sp,
                color = if (rank in 1..3) Color.White else Color(0xFFCFE6FF),
                shadow = Shadow(if (rank in 1..3) col.copy(alpha = 0.6f + 0.4f * glow) else Color.Black, Offset(0f, with(dens) { 1.dp.toPx() }), 6f)),
                modifier = Modifier.padding(horizontal = 4.dp))
        }
        return
    }
    Box(Modifier.clip(RoundedCornerShape(3.dp)).background(Color(0xCC15140F)).border(1.dp, col.copy(alpha = 0.7f), RoundedCornerShape(3.dp))
        .padding(horizontal = 6.dp, vertical = 2.dp)) {
        if (rank in 1..3) {
            val t = rememberTime()
            val glow = 0.5f + 0.5f * sin(t * 3f)
            val u = (t * 0.5f) % 1f
            Text("✦ " + I18n.t(title.optString("name")) + " ✦", style = TextStyle(fontFamily = PixelFont, fontFeatureSettings = NO_LIGA, fontSize = size.sp,
                brush = Brush.linearGradient(listOf(col, Color.White, col), start = Offset(-80f + 260f * u, 0f), end = Offset(20f + 260f * u, 24f)),
                shadow = Shadow(col.copy(alpha = glow), Offset.Zero, 8f + 8f * glow)))
        } else PT(title.optString("name"), size.sp, col)
    }
}

/** İlk 3 unvanı: altın/gümüş/bronz ince plaka, kayan parlama, üstünde rank kadar parıldayan ✦ */
@Composable
private fun SlimTitle(name: String, rank: Int, size: Float) {
    val col = rankColor(rank)
    val dark = when (rank) { 1 -> Color(0xFF6A4204); 2 -> Color(0xFF4A5462); else -> Color(0xFF5A2E10) }
    val t = rememberTime()
    val stars = 4 - rank
    Box(contentAlignment = Alignment.TopCenter) {
        Box(Modifier.padding(top = (size * 0.55f).dp).clip(RoundedCornerShape(2.dp))
            .drawBehind {
                val w = this.size.width; val h = this.size.height
                drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.9f), col, dark), 0f, h))
                drawRect(dark, style = Stroke(2f))
                drawRect(Color.White.copy(alpha = 0.5f), Offset(2f, 2f), Size(w - 4f, 2f))
                // uçlarda küçük elmas perçin
                for (x in listOf(5f, w - 5f)) {
                    val p = Path().apply { moveTo(x, h / 2 - 4f); lineTo(x + 3f, h / 2); lineTo(x, h / 2 + 4f); lineTo(x - 3f, h / 2); close() }
                    drawPath(p, dark)
                }
                val u = ((t * 0.35f + rank * 0.27f) % 1.4f) * (w + 120f) - 60f
                drawRect(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.6f), Color.Transparent), Offset(u - 30f, 0f), Offset(u + 30f, h)))
            }.padding(horizontal = 12.dp, vertical = 2.dp)) {
            Text(I18n.t(name), style = TextStyle(fontFamily = PixelFont, fontFeatureSettings = NO_LIGA, fontSize = size.sp, color = Color(0xFF1E1206),
                shadow = Shadow(Color.White.copy(alpha = 0.55f), Offset(0f, 1f), 0f)))
        }
        // parıldayan işaretler: plakanın üst kenarında, sırayla yanıp söner
        Row(horizontalArrangement = Arrangement.spacedBy((size * 0.5f).dp)) {
            for (i in 0 until stars) {
                val a = 0.35f + 0.65f * (0.5f + 0.5f * sin(t * 4f + i * 2.1f))
                Text("✦", style = TextStyle(fontSize = (size * 0.95f).sp, color = col.copy(alpha = a),
                    shadow = Shadow(Color.White.copy(alpha = a * 0.8f), Offset.Zero, 6f)))
            }
        }
    }
}

/** "YASAKLI" damgası (sıralamada ve profilde yasaklı oyuncular görünür kalır) */
@Composable
fun BannedStamp(size: Float = 13f, modifier: Modifier = Modifier) {
    Box(modifier.rotate(-8f).border(2.dp, Color(0xFFE0302A), RoundedCornerShape(2.dp)).background(Color(0x55300000)).padding(horizontal = 6.dp, vertical = 1.dp)) {
        PT("Yasaklı", size.sp, Color(0xFFFF5A4A))
    }
}

// =========================================================================== sıralama penceresi
@Composable
fun BoardDialog(close: () -> Unit, preview: JSONArray? = null) {
    var tab by remember { mutableIntStateOf(0) }
    var view by remember { mutableStateOf<String?>(null) }
    PxDialog("Sıralama", close, width = 860.dp) {
        Row(Modifier.fillMaxWidth().height(272.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // sol: kategoriler
            // kategoriler kaydırmasız: hepsi sütuna eşit bölünür
            Column(Modifier.width(160.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                (BOARD_CATS.map { it.name to it.icon } + ("Klanlar" to "people")).forEachIndexed { i, (n, ic) ->
                    val on = i == tab
                    Row(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(3.dp)).background(if (on) Color(0xFF4A3A1E) else Px.PanelDark)
                        .border(if (on) 2.dp else 0.dp, if (on) GOLD.copy(alpha = 0.7f) else Color.Transparent, RoundedCornerShape(3.dp))
                        .clickable { tab = i }.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        val art = if (i < BOARD_CATS.size) BOARD_CATS[i].art else "lb_clan"
                        if (art != null) ArtImage(art, Modifier.size(20.dp)) else Icon(ic, 18.dp, if (on) GOLD else Px.Sub)
                        Spacer(Modifier.width(8.dp))
                        PT(n, 13.sp, if (on) Px.Text else Px.Sub)
                    }
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight().pxPanel(Px.PanelDark).padding(8.dp)) {
                if (tab < BOARD_CATS.size) BoardList(BOARD_CATS[tab], preview) { view = it } else ClanRanking()
            }
        }
    }
    view?.let { PlayerProfileDialog(it) { view = null } }
}

@Composable
private fun BoardList(cat: BoardCat, preview: JSONArray?, open: (String) -> Unit) {
    var rows by remember(cat.kind) { mutableStateOf(preview) }
    var err by remember(cat.kind) { mutableStateOf("") }
    // sunucu tabloyu 15 dakikada bir hesaplar: ekran açıkken yenileme anı gelince kendiliğinden yeniden yüklenir
    var next by remember(cat.kind) { mutableLongStateOf(0L) }
    var now by remember { mutableLongStateOf(Pass.now()) }
    var me by remember(cat.kind) { mutableStateOf<JSONObject?>(null) }
    LaunchedEffect(cat.kind) {
        if (preview != null) return@LaunchedEffect
        while (true) {
            Account.board(cat.kind) { r -> r.onSuccess { rows = it; err = "" }.onFailure { if (rows == null) err = it.message ?: "Bağlantı Yok" } }
            Account.boardMe(cat.kind) { me = it }
            Account.boardNext(cat.kind) { next = it }
            do { kotlinx.coroutines.delay(1000); now = Pass.now() } while (next == 0L || now < next + 2000)
        }
    }
    BOARD_HOW[cat.kind]?.let {
        PT("Nasıl Girilir: $it İlk 10 \"${cat.title}\" unvanını kazanır.", 11.sp, Px.Sub, maxLines = 2)
        Spacer(Modifier.height(3.dp))
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        PT(cat.name, 18.sp, Px.Orange)
        Spacer(Modifier.width(8.dp))
        if (next > 0) PT("Yenilenme ${fmtLeft(next - now)}", 11.sp, Px.Sub)
        Spacer(Modifier.weight(1f))
        // V15: unvan adı yerine oyuncunun kendi sırası
        val mr = me?.optInt("rank") ?: 0
        if (mr > 0) {
            PT("Mevcut Sıralaman", 12.sp, Px.Sub)
            Spacer(Modifier.width(6.dp))
            PT("#$mr", 16.sp, if (mr <= 3) rankColor(mr) else if (mr <= 10) GOLD else Px.Text)
            Spacer(Modifier.width(6.dp))
            PT("· ${cat.unit(me?.optLong("v") ?: 0L)}", 12.sp, Px.Level)
        } else if (me != null) PT("Henüz Sıralamada Değilsin", 12.sp, Px.Sub)
    }
    Spacer(Modifier.height(6.dp))
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        val l = rows
        when {
            l == null -> PT(err.ifEmpty { "Yükleniyor…" }, 14.sp, Px.Sub, maxLines = 2)
            l.length() == 0 -> PT("Henüz Kimse Yok. İlk Sen Ol!", 14.sp, Px.Sub)
            else -> for (i in 0 until l.length()) {
                val o = l.getJSONObject(i)
                val rk = o.optInt("rank", i + 1)
                val me = o.optLong("id") == Account.id.value
                val bg = when (rk) { 1 -> Color(0x40FFC83A); 2 -> Color(0x30DCE4EE); 3 -> Color(0x30E0904A); else -> if (i % 2 == 0) Px.Row else Color(0x22000000) }
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(3.dp)).background(bg)
                    .border(if (me) 2.dp else 0.dp, if (me) Px.Name else Color.Transparent, RoundedCornerShape(3.dp))
                    .clickable { open(o.optLong("id").toString()) }.padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    RankMedal(rk, if (rk <= 3) 44.dp else 36.dp)
                    Spacer(Modifier.width(6.dp))
                    ProfileAvatar(o.optInt("avatar"), o.optString("frame"), 42.dp, photo = o.optString("photo"), account = o.optLong("id", -1))
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val clan = o.optString("clan").takeIf { it.isNotEmpty() && it != "null" }
                            if (clan != null) { PT("[$clan]", 13.sp, Px.Clan, raw = true); Spacer(Modifier.width(4.dp)) }
                            PT(o.optString("name"), 16.sp, if (o.optBoolean("banned")) Px.Sub else if (rk <= 3) rankColor(rk) else Px.Text, raw = true)
                            if (o.optBoolean("banned")) { Spacer(Modifier.width(6.dp)); BannedStamp(11f) }
                        }
                        val tt = o.optJSONObject("title")
                        if (tt != null) { Spacer(Modifier.height(2.dp)); TitleChip(tt, 10f) }
                    }
                    PT(cat.unit(o.optLong("v")), 15.sp, if (rk <= 3) rankColor(rk) else Px.Level)
                }
            }
        }
    }
}

// =========================================================================== oyuncu profili (başkalarının gördüğü)
/**
 * Bir oyuncunun herkese açık profili: fotoğraf, unvan, seviye, öldürme, oyun süresi, istatistikler, klan.
 * Yasaklıysa damgalı görünür. Kendi profilinse "Düzenle" açılır.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlayerProfileDialog(key: String, close: () -> Unit) {
    var p by remember(key) { mutableStateOf<JSONObject?>(null) }
    var err by remember(key) { mutableStateOf("") }
    var edit by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(key, reload) { Account.viewProfile(key) { r -> r.onSuccess { p = it }.onFailure { err = it.message ?: "Profil Bulunamadı" } } }
    val o = p
    val mine = o != null && o.optLong("id") == Account.id.value
    var reporting by remember { mutableStateOf(false) }
    PlayerProfileView(o, err, mine, close, { edit = true }, report = { reporting = true }) {
        Account.friendRequest(it) { r -> r.onSuccess { m -> Toaster.show(m) }.onFailure { e -> Toaster.show(e.message ?: "", false) } }
    }
    if (reporting && o != null) ReportDialog(o.optLong("id"), o.optString("name")) { reporting = false }
    var renaming by remember { mutableStateOf(false) }
    if (edit) ProfileEditor({ edit = false; reload++ }) { renaming = true }
    if (renaming) RenameDialog { renaming = false; reload++ }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlayerProfileView(o: JSONObject?, err: String, mine: Boolean, close: () -> Unit, edit: () -> Unit, report: () -> Unit = {}, addFriend: (String) -> Unit) {
    // geniş pencere: istatistikler 4'lü iki sıra, unvanlar ekranın altına kaymaz
    PxDialog(if (mine) "Profilim" else "Oyuncu Profili", close, width = 820.dp) {
        if (o == null || o.length() == 0) { PT(if (o != null) "Profil Bulunamadı" else err.ifEmpty { "Yükleniyor…" }, 15.sp, Px.Sub, maxLines = 2); return@PxDialog }
        val banned = o.optBoolean("banned")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.width(170.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(contentAlignment = Alignment.Center) {
                    ProfileAvatar(o.optInt("avatar"), o.optString("frame"), 132.dp, photo = o.optString("photo"))
                    if (banned) BannedStamp(18f)
                }
                Spacer(Modifier.height(6.dp))
                if (Mode.online) Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(9.dp).clip(CircleShape).background(if (o.optBoolean("online")) Px.Name else Color(0xFF5A5A50)))
                    Spacer(Modifier.width(5.dp))
                    PT(if (o.optBoolean("online")) "Çevrimiçi" else "Çevrimdışı", 12.sp, Px.Sub)
                }
                if (Mode.online) PT("ID: ${fmtId(o.optLong("id"))}", 12.sp, Px.Sub)
                // tuş sabit yerde (avatarın altında): unvan sayısı arttıkça aşağı kaymaz
                Spacer(Modifier.height(8.dp))
                if (mine) PxButton("Profili Düzenle", Modifier.fillMaxWidth(), icon = "profile", height = 40.dp, size = 14.sp) { edit() }
                else {
                    if (!banned) PxButton("Arkadaş Ekle", Modifier.fillMaxWidth(), icon = "people", color = Px.Blue, height = 40.dp, size = 14.sp) { addFriend(o.optString("name")) }
                    // profil fotoğrafı ve ad için hukuka aykırı içerik / telif bildirimi buradan da yapılır
                    Spacer(Modifier.height(4.dp))
                    PxButton("Şikâyet Et", Modifier.fillMaxWidth(), icon = "info", color = Px.Red, height = 32.dp, size = 12.sp) { report() }
                }
            }
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PT(o.optString("name"), 22.sp, if (banned) Px.Sub else Px.Name, raw = true)
                }
                o.optJSONObject("title")?.let { Spacer(Modifier.height(3.dp)); TitleChip(it, 13f) }
                o.optJSONObject("clan")?.let { c ->
                    Spacer(Modifier.height(4.dp))
                    PT("${c.optString("name")} · ${c.optString("rank_name")} · ${c.optString("title")}", 13.sp, Px.Clan)
                }
                if (banned) { Spacer(Modifier.height(4.dp)); PT("Bu Oyuncu Kuralları Çiğnediği İçin Yasaklandı.", 12.sp, Color(0xFFFF6A5A), maxLines = 2) }
                Spacer(Modifier.height(8.dp))
                val st = o.optJSONObject("stats") ?: JSONObject()
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatBox("star", "Seviye", "${o.optInt("level", 1)}", Px.Level)
                    StatBox("skull", "Zombi", fmtL(o.optLong("kills")), Color(0xFFFF8A7A))
                    StatBox("calendar", "Oyun Süresi", "${fmtL(o.optLong("hours"))} Saat", Px.Text)
                    StatBox("flame", "Titan", fmtL(st.optLong("titan")), BRONZE)
                    StatBox("shield", "Asker", fmtL(st.optLong("soldiers")), Px.Text)
                    StatBox("map", "Üs Fethi", fmtL(st.optLong("bases")), GOLD)
                    StatBox("paw", "Köpek Avı", fmtL(st.optLong("dog")), Px.Text)
                    StatBox("hammer", "Üretim", fmtL(st.optLong("crafted")), Px.Text)
                }
                val titles = o.optJSONArray("titles")
                if (titles != null && titles.length() > 0) {
                    Spacer(Modifier.height(8.dp))
                    PT("Kazanılan Unvanlar", 13.sp, Px.Sub)
                    Spacer(Modifier.height(3.dp))
                    // çok unvan varsa alan büyümez, kendi içinde kayar
                    FlowRow(Modifier.heightIn(max = 70.dp).verticalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (i in 0 until titles.length()) TitleChip(titles.getJSONObject(i), 10f)
                    }
                }
                TagRow(o.optJSONArray("tags"), Modifier.padding(top = 6.dp))
            }
        }
    }
}

/** Profil istatistiklerinde çizim ikonun yerine V10 piksel simge */
private val STAT_ART = mapOf("skull" to "lb_kills", "calendar" to "lb_time", "flame" to "lb_titan", "map" to "lb_bases", "paw" to "lb_dog",
    "hammer" to "lb_crafted")

@Composable
private fun StatBox(icon: String, label: String, value: String, col: Color) {
    Row(Modifier.width(130.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x55000000)).padding(horizontal = 6.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically) {
        val art = STAT_ART[icon]
        if (art != null) ArtImage(art, Modifier.size(20.dp)) else Icon(icon, 18.dp, Px.Sub)
        Spacer(Modifier.width(6.dp))
        Column {
            PT(label, 10.sp, Px.Sub)
            PT(value, 14.sp, col)
        }
    }
}

/** Kural listesi (lobi bilgi penceresi) */
val RULES = listOf(
    "Hile Ve Üçüncü Taraf Yazılım" to "Hile, hız/hasar değiştirici, otomatik tıklayıcı, bot, makro, oyun belleğini ya da ağ trafiğini değiştiren her türlü araç yasaktır. Root/emülatör ortamında oyunu değiştirmek de bu kapsamdadır.",
    "Hata İstismarı" to "Bulunan bir hatayı (eşya çoğaltma, duvardan geçme, sınırsız kaynak, ödülü tekrar alma vb.) kullanmak yasaktır. Hatayı gördüğünde ayarlardan ya da yöneticiye bildir.",
    "Hesap Paylaşımı Ve Satışı" to "Hesap, eşya, altın ya da elmas gerçek para karşılığı satılamaz, alınamaz ve kiralanamaz. Hesap anahtarını kimseyle paylaşma; paylaşılan hesaptaki kayıplardan oyuncu sorumludur.",
    "Çoklu Hesap" to "Etkinlik, sıralama, takas ya da klan ödüllerinden haksız kazanç sağlamak için birden fazla hesap kullanmak yasaktır.",
    "Dolandırıcılık" to "Takasta, klan deposunda ya da sohbette başka oyuncuyu kandırmak, sahte vaatlerle eşya almak yasaktır. Takasları her zaman oyunun güvenli takas penceresinden yap.",
    "Saygı Ve Sohbet" to "Küfür, hakaret, aşağılama, ırk, din, cinsiyet ya da kimlik üzerinden ayrımcılık, tehdit ve taciz yasaktır. Başkalarının kişisel bilgilerini paylaşmak yasaktır.",
    "Reklam Ve Spam" to "Başka oyun, site, sunucu ya da hizmetin reklamını yapmak, aynı mesajı tekrar tekrar göndermek ve sohbeti doldurmak yasaktır.",
    "İsim, Klan Adı Ve Fotoğraf" to "Uygunsuz, hakaret içeren, siyasi, müstehcen ya da başkasını taklit eden oyuncu adı, klan adı ve profil fotoğrafı kullanılamaz. Yöneticiler bunları değiştirebilir ya da kaldırabilir.",
    "Yönetici Taklidi" to "Yönetici, moderatör ya da Zenvex ekibinden biri gibi davranmak yasaktır. Yöneticiler hiçbir zaman hesap anahtarını istemez.",
    "PvP Alanları" to "Üs çevresi ve yüksek seviyeli bölgelerde PvP serbesttir ve oyunun parçasıdır. Ancak güvenli bölgelerde bekleyen oyuncuyu sürekli taciz etmek, yeni oyuncuları kasıtlı olarak tekrar tekrar öldürmek için takip etmek yasaktır.",
    "Klan Savaşları" to "Üs ele geçirme ve savunma serbesttir. Rakip klanla anlaşıp sıralama puanı, etkinlik puanı ya da ödül paylaşmak (puan ayarlama) yasaktır.",
    "Etkinlikler Ve Sıralama" to "Etkinlik puanını ya da sıralamayı hile, hata, çoklu hesap veya puan devriyle yükseltmek yasaktır. Haksız kazanılan ödüller ve unvanlar geri alınır.",
    "Ödeme Ve Elmas" to "Elmas ve ödüller yalnız oyun içinden kazanılır ya da resmi yoldan alınır. Ödeme iadesi istismarı ve izinsiz ödeme yasaktır.",
    "Bildirim" to "Kural ihlali gördüğünde oyuncunun adını, zamanını ve ne olduğunu yöneticiye bildir. Sahte şikayet de kural ihlalidir.",
    "Yönetici Kararları" to "Yöneticiler kurallara aykırı davranışlarda uyarı, susturma, eşya geri alma, sıralamadan çıkarma, geçici ya da kalıcı yasak uygulayabilir. Yasaklı oyuncular sıralamada yasaklı olarak görünür.",
    "Kuralların Güncellenmesi" to "Kurallar oyunun gelişimine göre güncellenebilir. Oyunu oynayarak güncel kuralları kabul etmiş olursun.",
)

/** Arkadaşlar ve özel mesajlar (sohbetin "Özel" sekmesi). Yalnız arkadaşlar arasında yazışılır. */
@Composable
fun FriendsPanel(modifier: Modifier = Modifier) {
    if (!Account.loggedIn) { PT("Arkadaşlar İçin Hesap Gerekli.", 14.sp, Px.Sub, modifier); return }
    var data by remember { mutableStateOf(JSONObject(com.zenvex.online.net.Backend.canned("zx_friends") ?: "{}")) }
    var tick by remember { mutableIntStateOf(0) }
    var open by remember { mutableStateOf<JSONObject?>(null) }
    var add by remember { mutableStateOf("") }
    LaunchedEffect(tick) { Account.friends { r -> r.onSuccess { data = it } } }
    LaunchedEffect(Unit) { while (true) { delay(8000); tick++ } }
    val res: (Result<String>) -> Unit = { r -> r.onSuccess { Toaster.show(it) }.onFailure { Toaster.show(it.message ?: "", false) }; tick++ }
    val o = open
    if (o != null) { DmThread(o, modifier) { open = null; tick++ }; return }
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Field(add, { add = it.take(16) }, "Oyuncu Adı", Modifier.weight(1f)) { Account.friendRequest(add, res); add = "" }
            Spacer(Modifier.width(6.dp))
            PxButton("Ekle", height = 44.dp, size = 14.sp, icon = "plus") { Account.friendRequest(add, res); add = "" }
        }
        Spacer(Modifier.height(6.dp))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            val inc = data.optJSONArray("incoming") ?: JSONArray()
            if (inc.length() > 0) PT("Arkadaşlık İstekleri", 13.sp, Px.Clan)
            for (i in 0 until inc.length()) {
                val f = inc.getJSONObject(i)
                Row(Modifier.fillMaxWidth().background(Color(0x40B08A2A)).padding(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    ProfileAvatar(f.optInt("avatar"), "", 30.dp, account = f.optLong("id", -1))
                    Spacer(Modifier.width(6.dp))
                    PT("${f.optString("name")} · Sv ${f.optInt("level")}", 14.sp, modifier = Modifier.weight(1f))
                    PxButton("Kabul", height = 30.dp, size = 12.sp) { Account.friendRespond(f.optLong("id"), true, res) }
                    Spacer(Modifier.width(4.dp))
                    PxButton("Ret", height = 30.dp, size = 12.sp, color = Px.Dark) { Account.friendRespond(f.optLong("id"), false, res) }
                }
            }
            val fr = data.optJSONArray("friends") ?: JSONArray()
            PT("Arkadaşlar (${fr.length()})", 13.sp, Px.Clan)
            if (fr.length() == 0) PT("Henüz Arkadaşın Yok. Adıyla Ekleyebilirsin.", 12.sp, Px.Sub)
            for (i in 0 until fr.length()) {
                val f = fr.getJSONObject(i)
                Row(Modifier.fillMaxWidth().background(Px.Row).clickable { open = f }.padding(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    ProfileAvatar(f.optInt("avatar"), f.optString("frame"), 30.dp, account = f.optLong("id", -1))
                    Spacer(Modifier.width(6.dp))
                    Box(Modifier.size(8.dp).clip(CircleShape).background(if (f.optBoolean("online")) Px.Name else Px.Sub))
                    Spacer(Modifier.width(6.dp))
                    PT(f.optString("name"), 14.sp, modifier = Modifier.weight(1f), raw = true)
                    PT("Sv ${f.optInt("level")}", 12.sp, Px.Level)
                    if (f.optInt("unread") > 0) Box(Modifier.padding(start = 6.dp).size(18.dp).clip(CircleShape).background(Color(0xFFE02828)), contentAlignment = Alignment.Center) {
                        PT("${f.optInt("unread")}", 10.sp)
                    }
                }
            }
            val out = data.optJSONArray("outgoing") ?: JSONArray()
            for (i in 0 until out.length()) PT("⌛ ${out.getJSONObject(i).optString("name")} · İstek Bekliyor", 11.sp, Px.Sub)
        }
    }
}

@Composable
private fun DmThread(f: JSONObject, modifier: Modifier, back: () -> Unit) {
    val msgs = remember { mutableStateListOf<JSONObject>() }
    var last by remember { mutableLongStateOf(0L) }
    var text by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    val state = rememberLazyListState()
    val id = f.optLong("id")
    fun pull() = Account.dmList(id, last) { r ->
        r.onSuccess { a ->
            for (i in 0 until a.length()) { val m = a.getJSONObject(i); msgs += m; last = maxOf(last, m.optLong("id")) }
        }
    }
    LaunchedEffect(id) { while (true) { pull(); delay(3000) } }
    LaunchedEffect(msgs.size) { if (msgs.isNotEmpty()) state.animateScrollToItem(msgs.size - 1) }
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PxIcon("back", size = 34.dp) { back() }
            Spacer(Modifier.width(8.dp))
            ProfileAvatar(f.optInt("avatar"), f.optString("frame"), 30.dp, account = f.optLong("id", -1))
            Spacer(Modifier.width(6.dp))
            PT(f.optString("name"), 16.sp, Px.Name, Modifier.weight(1f), raw = true)
            PxIcon("trash", size = 34.dp, tint = Color(0xFFE07060)) { confirm = true }
        }
        Spacer(Modifier.height(6.dp))
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(msgs) { m ->
                val mine = m.optBoolean("mine")
                Box(Modifier.fillMaxWidth(), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
                    Box(Modifier.widthIn(max = 300.dp).background(if (mine) Color(0xC02E4A2A) else Color(0xC0302E28)).padding(horizontal = 8.dp, vertical = 5.dp)) {
                        PT(m.optString("text"), 14.sp, maxLines = 6, raw = true)
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            var wait by remember { mutableLongStateOf(0L) }
            LaunchedEffect(wait) { if (wait > 0) { delay(200); wait = Online.chatWait() } }
            fun go() {
                if (Online.chatLocked()) { Toaster.show("Sohbet ${Online.CHAT_LEVEL}. Seviyede Açılır", false); return }
                if (Online.chatWait() > 0) { Toaster.show("${(Online.chatWait() + 999) / 1000} Sn Bekle", false); return }
                val t = text.trim(); if (t.isEmpty()) return
                text = ""
                Account.dmSend(id, t) { r -> r.onSuccess { pull() }.onFailure { Toaster.show(it.message ?: "", false) } }
                Online.markSent(); wait = Online.chatWait()
            }
            Field(text, { if (it.length <= 200) text = it }, "Özel Mesaj…", Modifier.weight(1f)) { go() }
            Spacer(Modifier.width(6.dp))
            if (wait > 0) Box(Modifier.size(44.dp).pxPanel(Px.PanelDark), contentAlignment = Alignment.Center) { PT("${(wait + 999) / 1000}", 16.sp, Px.Sub) }
            else PxButton("", height = 44.dp, icon = "play", color = Px.Blue) { go() }
        }
    }
    if (confirm) PxDialog("Arkadaşlıktan Çıkar?", { confirm = false }) {
        PxButton("Çıkar", Modifier.fillMaxWidth(), Px.Red, height = 40.dp) {
            Account.friendRemove(id) { confirm = false; back() }
        }
    }
}

// =========================================================================== posta kutusu
/** Posta: yalnız ödüller ve etkinlik duyuruları. 30 gün sonra kendiliğinden silinir; yıldızlananlar kalır. */
@Composable
fun MailScreen(close: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { GameSession.prefs() }
    // ilk açılışta bildirim izni (Android 13+) için özel ekran
    var askNotif by remember {
        mutableStateOf(Build.VERSION.SDK_INT >= 33 && !prefs.getBoolean("notif_asked", false) &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
    }
    var list by remember { mutableStateOf<JSONArray?>(null) }
    var err by remember { mutableStateOf("") }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(tick) {
        if (Account.loggedIn) Account.mail { r -> r.onSuccess { list = it }.onFailure { err = it.message ?: "" } }
    }
    if (askNotif) {
        NotifPermissionScreen { prefs.edit().putBoolean("notif_asked", true).apply(); askNotif = false }
        return
    }
    MailView(list, err, Account.loggedIn, close,
        claim = { m ->
            // ekler oyundaki karaktere eklenir: oturum yoksa (lobide) alınmaz, posta kaybolmaz
            if (com.zenvex.online.game.Session.state.value != com.zenvex.online.game.Session.State.Live) {
                Toaster.show("Ekleri Almak İçin Oyuna Gir", false); return@MailView
            }
            Account.claimMail(m.optLong("id")) { r ->
                r.onSuccess { g ->
                    val res = GameSession.cmd("mail_claim", "gold" to g.optInt("gold"), "gems" to g.optInt("gems"), "xp" to g.optInt("xp"),
                        "items" to (g.optJSONArray("items") ?: JSONArray()))
                    Toaster.show(res.msg, res.ok); GameSession.save(cloud = true); tick++
                }.onFailure { Toaster.show(it.message ?: "Hata", false) }
            }
        },
        favorite = { m -> Account.favoriteMail(m.optLong("id"), !m.optBoolean("favorite")) { e -> if (e != null) Toaster.show(e, false); tick++ } },
        remove = { m -> Account.removeMail(m.optLong("id")) { e -> if (e != null) Toaster.show(e, false) else Toaster.show("Posta Silindi"); tick++ } },
    )
}

private fun hasGift(m: JSONObject) = m.optInt("gold") > 0 || m.optInt("gems") > 0 || m.optInt("xp") > 0 || (m.optJSONArray("items")?.length() ?: 0) > 0

private fun daysLeft(m: JSONObject): Int? {
    if (m.isNull("expires") || !m.has("expires")) return null
    return ((m.optLong("expires") - System.currentTimeMillis()) / 86_400_000L).toInt().coerceAtLeast(0)
}

@Composable
internal fun MailView(
    list: JSONArray?, err: String, logged: Boolean, close: () -> Unit,
    claim: (JSONObject) -> Unit, favorite: (JSONObject) -> Unit, remove: (JSONObject) -> Unit,
) {
    var sel by remember { mutableIntStateOf(0) }
    var confirmDel by remember { mutableStateOf<JSONObject?>(null) }
    PxFrame("Posta Kutusu", "mail", close, right = {
        PT("Ödüller Ve Duyurular · 30 Günde Silinir (Yıldızlılar Kalır)", 12.sp, Px.Sub)
    }) {
        if (!logged) { PT("Posta İçin Hesap Gerekli (Lobi → Profil → Hesap Aç).", 15.sp, Px.Sub, maxLines = 3); return@PxFrame }
        val l = list
        if (l == null || l.length() == 0) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                PT(if (l == null) err.ifEmpty { "Yükleniyor…" } else "Posta Kutun Boş", 16.sp, Px.Sub)
            }
            return@PxFrame
        }
        val mails = (0 until l.length()).map { l.getJSONObject(it) }
        val cur = mails.getOrNull(sel.coerceAtMost(mails.size - 1))
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LazyColumn(Modifier.width(330.dp).fillMaxHeight().pxPanel(Px.PanelDark).padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(mails.size) { i ->
                    val m = mails[i]
                    Row(Modifier.fillMaxWidth().background(if (i == sel) Color(0x553A6AB0) else Px.Row).clickable { sel = i }.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(when (m.optString("kind")) { "event" -> "calendar"; "clan" -> "people"; "system" -> "info"; else -> "gift" }, 22.dp,
                            if (!m.optBoolean("read")) Px.Clan else Px.Sub)
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            PT(m.optString("title"), 15.sp, if (!m.optBoolean("read")) Px.Clan else Px.Text)
                            val d = daysLeft(m)
                            PT(m.optString("from") + if (d != null) " · $d Gün" else " · Kalıcı", 11.sp, if (d != null && d <= 3) Color(0xFFE07060) else Px.Sub)
                        }
                        if (m.optBoolean("favorite")) Icon("star", 18.dp, Px.Clan)
                        if (hasGift(m) && !m.optBoolean("claimed")) Box(Modifier.padding(start = 4.dp).size(8.dp).background(Px.Name))
                    }
                }
            }
            if (cur != null) Column(Modifier.weight(1f).fillMaxHeight().pxPanel(Px.Panel).padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PT(cur.optString("title"), 20.sp, Px.Orange, Modifier.weight(1f))
                    PxIcon("star", size = 38.dp, tint = if (cur.optBoolean("favorite")) Px.Clan else Px.Sub) { favorite(cur) }
                    Spacer(Modifier.width(6.dp))
                    PxIcon("trash", size = 38.dp, tint = Color(0xFFE07060)) {
                        if (hasGift(cur) && !cur.optBoolean("claimed")) confirmDel = cur else remove(cur)
                    }
                }
                PT("Gönderen: ${cur.optString("from")}", 12.sp, Px.Sub)
                Spacer(Modifier.height(8.dp))
                PT(cur.optString("body"), 15.sp, Px.Text, maxLines = 8)
                Spacer(Modifier.weight(1f))
                if (hasGift(cur)) {
                    PT("Ekler", 14.sp, Px.Clan)
                    Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (cur.optInt("gold") > 0) GiftBox("coin", "${fmt(cur.optInt("gold"))}", Px.Clan)
                        if (cur.optInt("gems") > 0) GiftBox("gem", "${cur.optInt("gems")}", Color(0xFF7FE0FF), bound = true)
                        if (cur.optInt("xp") > 0) GiftBox("star", "${cur.optInt("xp")} XP", Px.Level)
                        val items = cur.optJSONArray("items") ?: JSONArray()
                        for (k in 0 until items.length()) {
                            val it = items.getJSONObject(k)
                            PxSlot(JSONObject().put("id", it.optString("id")).put("count", it.optInt("n")), 52.dp)
                        }
                    }
                    if (cur.optBoolean("claimed")) PT("Alındı", 15.sp, Px.Sub)
                    else PxButton("Ekleri Al", Modifier.fillMaxWidth(), height = 44.dp, size = 17.sp, icon = "gift") { claim(cur) }
                }
            }
        }
    }
    confirmDel?.let { m ->
        PxDialog("Posta Silinsin Mi?", { confirmDel = null }) {
            PT("Bu postanın ekleri henüz alınmadı. Silersen ekler kaybolur.", 14.sp, Px.Text, maxLines = 3)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PxButton("Vazgeç", Modifier.weight(1f), Px.Dark, height = 40.dp, size = 15.sp) { confirmDel = null }
                PxButton("Sil", Modifier.weight(1f), Px.Red, height = 40.dp, size = 15.sp) { remove(m); confirmDel = null }
            }
        }
    }
}

@Composable
private fun GiftBox(icon: String, v: String, col: Color, bound: Boolean = false) {
    Column(Modifier.pxPanel(Px.PanelDark).padding(horizontal = 8.dp, vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, 20.dp, col); Spacer(Modifier.width(4.dp)); PT(v, 14.sp, col)
        }
        // hesaba bağlı ödül simgesi: kilit + yazı
        if (bound) Row(verticalAlignment = Alignment.CenterVertically) { Icon("lock", 11.dp, Px.Sub); PT(" Hesaba Bağlı", 9.sp, Px.Sub) }
    }
}

// =========================================================================== bildirim izni
/**
 * Bildirim izni ekranı: piksel posta güvercini zarfı taşıyarak süzülür, zil sallanır. "İzin Ver" sistem iznini ister.
 */
@Composable
fun NotifPermissionScreen(done: () -> Unit) {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        Toaster.show(if (ok) "Bildirimler Açık" else "Bildirimleri Ayarlardan Açabilirsin", ok); done()
    }
    NotifPermissionView(
        allow = { if (Build.VERSION.SDK_INT >= 33) launcher.launch(Manifest.permission.POST_NOTIFICATIONS) else done() },
        later = done,
    )
}

@Composable
internal fun NotifPermissionView(allow: () -> Unit, later: () -> Unit) {
    val t = rememberTime()
    Box(Modifier.fillMaxSize().background(Color(0xE0101014)), contentAlignment = Alignment.Center) {
        Column(Modifier.width(520.dp).pxPanel(Px.Panel).padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(Modifier.fillMaxWidth().height(150.dp)) {
                val px = 6.dp.toPx()
                fun block(x: Int, y: Int, c: Color, ox: Float, oy: Float) = drawRect(c, Offset(ox + x * px, oy + y * px), Size(px, px))
                // gökyüzü şeridi + yıldızlar
                for (k in 0 until 18) {
                    val a = 0.3f + 0.7f * (0.5f + 0.5f * sin(t * 2f + k))
                    drawRect(Color(0xFFFFF2B0).copy(alpha = a), Offset((k * 97f) % size.width, (k * 53f) % (size.height * 0.7f)), Size(px * 0.6f, px * 0.6f))
                }
                // zil: sağa sola sallanır
                val bx = size.width * 0.72f; val by = size.height * 0.2f
                val swing = sin(t * 7f) * 10f
                rotateBell(swing, bx + 4 * px, by) {
                    val bell = listOf("..XXXX..", ".XYYYYX.", ".XYYYYX.", "XYYYYYYX", "XYYYYYYX", "XXXXXXXX", "...XX...")
                    bell.forEachIndexed { r, row -> row.forEachIndexed { c, ch ->
                        if (ch == 'X') block(c, r, Color(0xFF8A5A10), bx, by) else if (ch == 'Y') block(c, r, Color(0xFFFFC83A), bx, by)
                    } }
                }
                // zarf: yukarı aşağı süzülerek gelir
                val ex = size.width * 0.22f + sin(t * 1.3f) * 30f; val ey = size.height * 0.35f + sin(t * 2.6f) * 10f
                val env = listOf("XXXXXXXXXXXX", "XWWWWWWWWWWX", "XRWWWWWWWWRX", "XWRWWWWWWRWX", "XWWRRWWRRWWX", "XWWWWRRWWWWX", "XWWWWWWWWWWX", "XXXXXXXXXXXX")
                env.forEachIndexed { r, row -> row.forEachIndexed { c, ch ->
                    val col = when (ch) { 'X' -> Color(0xFF3A2A1A); 'W' -> Color(0xFFF2E8D0); 'R' -> Color(0xFFD04A3A); else -> Color.Transparent }
                    if (col != Color.Transparent) block(c, r, col, ex, ey)
                } }
                // ses dalgaları
                for (k in 0..2) {
                    val ph = ((t * 1.2f + k / 3f) % 1f)
                    drawCircle(Color(0xFFFFC83A).copy(alpha = (1 - ph) * 0.6f), px * (3 + ph * 8), Offset(bx + 4 * px, by + 3 * px), style = androidx.compose.ui.graphics.drawscope.Stroke(px * 0.5f))
                }
            }
            PT("Haberdar Ol!", 26.sp, Px.Orange, outline = true)
            Spacer(Modifier.height(6.dp))
            PT("Ödül postaları, etkinlik duyuruları, arkadaşlık istekleri ve klan davetleri geldiğinde sana haber verelim mi?", 15.sp, Px.Text,
                maxLines = 3)
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PxButton("Şimdi Değil", color = Px.Dark, height = 46.dp, size = 16.sp) { later() }
                PxButton("İzin Ver", height = 46.dp, size = 18.sp, icon = "check") { allow() }
            }
        }
    }
}

private inline fun androidx.compose.ui.graphics.drawscope.DrawScope.rotateBell(deg: Float, px: Float, py: Float, block: () -> Unit) {
    drawContext.canvas.save()
    drawContext.transform.rotate(deg, Offset(px, py))
    block()
    drawContext.canvas.restore()
}

/**
 * Şikâyet nedenleri (sunucuya metin olarak gider). Son dördü hukuka aykırı içerik bildirimidir (5651 m.9, 5846 Ek m.4):
 * yöneticiler 24 saat içinde yanıtlar, telif ihlalinde içerik en geç 3 gün içinde kaldırılır.
 */
internal val REPORT_REASONS = listOf("Hile", "Küfür / Hakaret", "Spam / Reklam", "Uygunsuz İsim", "Dolandırıcılık",
    "Uygunsuz Profil Fotoğrafı", "Telif Hakkı İhlali", "Kişisel Veri Paylaşımı", "Hukuka Aykırı İçerik", "Diğer")

/**
 * Oyunda başka bir oyuncuya dokununca: solda oyuncu kartı (resim, çerçeve, ad, seviye, klan, unvan), sağda eylemler:
 * Fısıltı (yalnız ona giden mesaj), Takas Teklif Et, Arkadaş Ekle, Profili Gör, Şikâyet Et.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlayerMenu(uid: String, name: String, close: () -> Unit, trade: () -> Unit, profile: () -> Unit) {
    var p by remember(uid) { mutableStateOf<JSONObject?>(null) }
    var mode by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    LaunchedEffect(uid) { Account.viewProfile(name) { r -> r.onSuccess { p = it } } }
    val target = uid.removePrefix("a").toLongOrNull()
    val quiet = remember { MutableInteractionSource() }
    // dışarı dokunmak kapatır değil: yalnız X (yanlışlıkla kapanmasın); dokunuş oyuna geçmez
    Box(Modifier.fillMaxSize().background(Color(0x66000000)).clickable(quiet, null) {}.imePadding(), contentAlignment = Alignment.CenterEnd) {
        Row(Modifier.padding(end = 24.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // ---- oyuncu kartı
            PxPanel(Modifier.width(250.dp), color = Color(0xF0201F1C), pad = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PT(name, 18.sp, Px.Name, Modifier.weight(1f))
                    PxIcon("close", size = 32.dp) { close() }
                }
                Spacer(Modifier.height(8.dp))
                val o = p
                Box(Modifier.align(Alignment.CenterHorizontally)) {
                    ProfileAvatar(o?.optInt("avatar") ?: 1, o?.optString("frame") ?: "", 110.dp, photo = o?.optString("photo")?.takeIf { it != "null" } ?: "")
                }
                Spacer(Modifier.height(6.dp))
                if (o == null) PT("Yükleniyor…", 12.sp, Px.Sub, Modifier.align(Alignment.CenterHorizontally))
                else {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        PT("Sv ${o.optInt("level", 1)}", 15.sp, Px.Level)
                        Spacer(Modifier.width(10.dp))
                        PT("${fmtL(o.optLong("kills"))} Öldürme", 13.sp, Color(0xFFFF8A7A))
                    }
                    o.optJSONObject("clan")?.let { c -> PT("${c.optString("name")} · ${c.optString("rank_name")}", 12.sp, Px.Clan, Modifier.align(Alignment.CenterHorizontally)) }
                    o.optJSONObject("title")?.let { Spacer(Modifier.height(4.dp)); Box(Modifier.align(Alignment.CenterHorizontally)) { TitleChip(it, 11f) } }
                }
            }
            // ---- eylemler
            PxPanel(Modifier.width(250.dp), color = Color(0xF0201F1C), pad = 10.dp) {
                when (mode) {
                    "whisper" -> {
                        PT("$name Adlı Oyuncuya Fısılda", 13.sp, Px.Clan)
                        Spacer(Modifier.height(6.dp))
                        Field(msg, { if (it.length <= 140) msg = it }, "Mesajın…", Modifier.fillMaxWidth()) {
                            Online.whisper(uid, name, msg)?.let { Toaster.show(it, false) } ?: run { msg = ""; mode = "" }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            PxButton("Gönder", Modifier.weight(1f), color = Px.Green, height = 40.dp, size = 14.sp) {
                                Online.whisper(uid, name, msg)?.let { Toaster.show(it, false) } ?: run { Toaster.show("Fısıltı Gönderildi"); msg = ""; mode = "" }
                            }
                            PxButton("Geri", color = Px.Dark, height = 40.dp, size = 14.sp) { mode = "" }
                        }
                    }
                    "report" -> {
                        // V15 (R41c): neden seç + kısa açıklama (yönetici bildirimde iki profili yan yana görür)
                        PT("Neden Şikâyet Ediyorsun?", 13.sp, Px.Clan)
                        Spacer(Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            for (r in REPORT_REASONS) {
                                val on = reason == r
                                Box(Modifier.clip(RoundedCornerShape(3.dp)).background(if (on) Color(0xFFB0402E) else Color(0xCC5A2420))
                                    .border(if (on) 2.dp else 0.dp, if (on) Color.White else Color.Transparent, RoundedCornerShape(3.dp))
                                    .clickable { reason = r }.padding(horizontal = 9.dp, vertical = 7.dp)) { PT(r, 12.sp) }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Field(note, { if (it.length <= 200) note = it }, "Ne oldu? (İsteğe bağlı, en çok 200 harf)", Modifier.fillMaxWidth())
                        PT("${note.length}/200", 10.sp, Px.Sub)
                        Spacer(Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            PxButton("Şikâyet Et", Modifier.weight(1f), color = Px.Red, height = 38.dp, size = 13.sp, enabled = reason.isNotEmpty()) {
                                if (target == null) { Toaster.show("Misafir Oyuncu Şikâyet Edilemez", false); return@PxButton }
                                Account.report(target, reason, note) { e -> if (e != null) Toaster.show(e, false) else Toaster.show("Şikâyetin Yöneticilere İletildi") }
                                mode = ""; reason = ""; note = ""
                            }
                            PxButton("Geri", color = Px.Dark, height = 38.dp, size = 13.sp) { mode = "" }
                        }
                    }
                    else -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        PxButton("Fısıltı", Modifier.fillMaxWidth(), color = Px.Green, icon = "chat", height = 44.dp, size = 15.sp) { mode = "whisper" }
                        PxButton("Takas Teklif Et", Modifier.fillMaxWidth(), color = Px.Green, icon = "trade", height = 44.dp, size = 15.sp) { trade() }
                        PxButton("Arkadaş Ekle", Modifier.fillMaxWidth(), color = Px.Blue, icon = "people", height = 44.dp, size = 15.sp) {
                            Account.friendRequest(name) { r -> r.onSuccess { Toaster.show(it) }.onFailure { Toaster.show(it.message ?: "", false) } }
                        }
                        PxButton("Profili Gör", Modifier.fillMaxWidth(), color = Px.Dark, icon = "profile", height = 44.dp, size = 15.sp) { profile() }
                        PxButton("Şikâyet Et", Modifier.fillMaxWidth(), color = Px.Red, icon = "info", height = 44.dp, size = 15.sp) { mode = "report" }
                    }
                }
            }
        }
    }
}

/**
 * Ayarlar → Destek (R41b): konu, açıklama, en çok 10 fotoğraf (her biri en çok 10 MB). Aynı cihazdan 15 dakikada bir
 * talep. Yanıt posta kutusuna gelir.
 */
@Composable
fun androidx.compose.foundation.layout.ColumnScope.SupportSection() {
    val ctx = LocalContext.current
    var topic by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    val photos = remember { mutableStateListOf<Uri>() }
    var sending by remember { mutableStateOf(false) }
    var prog by remember { mutableStateOf("") }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(Support.MAX_PHOTOS)) { list ->
        for (u in list) if (photos.size < Support.MAX_PHOTOS && u !in photos) photos += u
    }
    if (!Account.loggedIn) {
        PT("Destek", 18.sp, Px.Clan)
        PT("Bir sorun mu var? Yaz, gerekirse ekran görüntüsü ekle. Yanıtımız posta kutuna gelir.", 12.sp, Px.Sub, maxLines = 2)
        Spacer(Modifier.height(8.dp))
        PT("Destek talebi için hesabına gir.", 13.sp, Px.Hard)
        return
    }
    // iki sütun, kaydırma yok: solda konu ve metin, sağda fotoğraflar ve gönder
    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(Modifier.weight(1.2f).fillMaxHeight()) {
            PT("Destek", 16.sp, Px.Clan)
            PT("Bir sorun mu var? Yaz, gerekirse ekran görüntüsü ekle. Yanıtımız posta kutuna gelir.", 11.sp, Px.Sub, maxLines = 2)
            Spacer(Modifier.height(4.dp))
            PT("Konu", 12.sp, Px.Text)
            Spacer(Modifier.height(3.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (t in Support.TOPICS) {
                    val on = topic == t
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(3.dp)).background(if (on) Color(0xE6524428) else Color(0xCC23221D))
                        .border(2.dp, if (on) Px.Clan else Px.Edge, RoundedCornerShape(3.dp)).clickable { topic = t }
                        .padding(vertical = 6.dp), contentAlignment = Alignment.Center) { PT(t, 12.sp, if (on) Px.Text else Px.Sub) }
                }
            }
            Spacer(Modifier.height(5.dp))
            Field(body, { if (it.length <= 2000) body = it }, "Ne oldu? Ne zaman, hangi ekranda, ne yaparken…", Modifier.fillMaxWidth().weight(1f), multiline = true)
            PT("${body.length}/2000", 10.sp, Px.Sub)
        }
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PxButton("Fotoğraf Ekle", color = Px.Blue, icon = "plus", height = 34.dp, size = 12.sp, enabled = photos.size < Support.MAX_PHOTOS && !sending) {
                    pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                Spacer(Modifier.width(8.dp))
                PT("${photos.size}/${Support.MAX_PHOTOS}", 12.sp, Px.Sub)
            }
            PT("Her biri en çok 10 MB", 11.sp, Px.Sub)
            if (photos.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (u in photos.toList()) {
                        val thumb = remember(u) {
                            runCatching {
                                ctx.contentResolver.openInputStream(u)?.use { s ->
                                    android.graphics.BitmapFactory.decodeStream(s, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = 8 })
                                }?.asImageBitmap()
                            }.getOrNull()
                        }
                        Box(Modifier.size(52.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFF15140F))) {
                            if (thumb != null) androidx.compose.foundation.Image(thumb, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            Box(Modifier.align(Alignment.TopEnd).size(20.dp).background(Color(0xCC8A2A22)).clickable { photos.remove(u) },
                                contentAlignment = Alignment.Center) { PT("✕", 11.sp) }
                        }
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            PxButton(if (sending) prog.ifEmpty { "Gönderiliyor…" } else "Gönder", Modifier.fillMaxWidth(), color = Px.Green, icon = "mail", height = 40.dp, size = 14.sp,
                enabled = !sending && topic.isNotEmpty() && body.trim().length >= 10) {
                sending = true; prog = ""
                Support.send(ctx, topic, body.trim(), photos.toList(), progress = { k, n -> prog = "Fotoğraf $k/$n yüklendi" }) { err ->
                    sending = false
                    if (err != null) Toaster.show(err, false)
                    else { Toaster.show("Talebin alındı. Yanıtımız posta kutuna gelecek."); topic = ""; body = ""; photos.clear() }
                }
            }
            PT("Aynı cihazdan 15 dakikada bir talep gönderilebilir.", 10.sp, Px.Sub, maxLines = 2)
        }
    }
}

// =========================================================================== yönetici: destek ve bildirimler
/** İki profil kartı yan yana gösterilen kısa hesap özeti (seviye, klan, cihaz, bildirim sayıları, son sohbet) */
@Composable
internal fun AccountCard(o: JSONObject?, title: String, open: (Long) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(4.dp)).background(Color(0x66000000)).clickable { o?.let { open(it.optLong("id")) } }.padding(8.dp)) {
        PT(title, 11.sp, Px.Sub)
        if (o == null) { PT("—", 13.sp); return@Column }
        Row(verticalAlignment = Alignment.CenterVertically) {
            ProfileAvatar(o.optInt("avatar"), o.optString("frame"), 40.dp, photo = o.optString("photo"))
            Spacer(Modifier.width(6.dp))
            Column {
                PT(o.optString("name"), 14.sp, if (o.optBoolean("banned")) Color(0xFFFF6A5A) else Px.Name, maxLines = 1)
                PT("Sv ${o.optInt("level")} · ${o.optString("clan").takeIf { it.isNotEmpty() && it != "null" } ?: "Klansız"}", 11.sp, Px.Sub, maxLines = 1)
            }
        }
        PT("ID ${o.optLong("id")} · Cihaz ${o.optString("device").take(10)}", 10.sp, Px.Sub, maxLines = 1)
        PT("Hakkında ${o.optInt("reported")} bildirim · Gönderdiği ${o.optInt("reports_made")}", 10.sp, Px.Orange, maxLines = 1)
        val chat = o.optJSONArray("chat") ?: JSONArray()
        for (i in 0 until chat.length().coerceAtMost(3)) PT("“${chat.optString(i)}”", 10.sp, Px.Text, maxLines = 1)
    }
}

@Composable
internal fun AdminReportsTab(open: (Long) -> Unit, report: (String, Boolean) -> Unit) {
    var showOpen by remember { mutableStateOf(true) }
    var tick by remember { mutableIntStateOf(0) }
    var list by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    LaunchedEffect(showOpen, tick) {
        Support.adminReports(showOpen) { r -> r.onSuccess { list = JSONArray(it).objs() }.onFailure { report(it.message ?: "", false) } }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        PxButton("Açık", color = if (showOpen) Px.Green else Px.Dark, height = 34.dp, size = 12.sp) { showOpen = true }
        PxButton("Kapanan", color = if (!showOpen) Px.Green else Px.Dark, height = 34.dp, size = 12.sp) { showOpen = false }
    }
    Spacer(Modifier.height(6.dp))
    if (list.isEmpty()) PT(if (showOpen) "Açık bildirim yok" else "Kapanan bildirim yok", 13.sp, Px.Sub)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (o in list) Column(Modifier.fillMaxWidth().pxPanel(Px.PanelDark).padding(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PT(o.optString("reason"), 14.sp, Px.Orange, Modifier.weight(1f))
                PT(ts(o.optLong("at")), 11.sp, Px.Sub)
            }
            if (o.optString("note").isNotEmpty()) PT("“${o.optString("note")}”", 12.sp, Px.Text, maxLines = 4)
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AccountCard(o.optJSONObject("reporter"), "Bildiren", open, Modifier.weight(1f))
                AccountCard(o.optJSONObject("target"), "Bildirilen", open, Modifier.weight(1f))
            }
            if (showOpen) {
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PxButton("Bildirilenin Dosyası", color = Px.Blue, height = 32.dp, size = 11.sp) { open(o.optJSONObject("target")?.optLong("id") ?: 0L) }
                    for ((label, act) in listOf("Haklı (İşlem Yapıldı)" to "action", "Asılsız" to "dismissed")) {
                        PxButton(label, color = Px.Dark, height = 32.dp, size = 11.sp) {
                            Support.adminReportDone(o.optLong("id"), act) { r -> r.onSuccess { report(it, true); tick++ }.onFailure { report(it.message ?: "", false) } }
                        }
                    }
                }
            } else PT("Sonuç: ${o.optString("action")}", 11.sp, Px.Sub)
        }
    }
}

@Composable
internal fun AdminSupportTab(open: (Long) -> Unit, report: (String, Boolean) -> Unit) {
    var showOpen by remember { mutableStateOf(true) }
    var tick by remember { mutableIntStateOf(0) }
    var list by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    LaunchedEffect(showOpen, tick) {
        Support.adminList(showOpen) { r -> r.onSuccess { list = JSONArray(it).objs() }.onFailure { report(it.message ?: "", false) } }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        PxButton("Açık", color = if (showOpen) Px.Green else Px.Dark, height = 34.dp, size = 12.sp) { showOpen = true }
        PxButton("Yanıtlanan", color = if (!showOpen) Px.Green else Px.Dark, height = 34.dp, size = 12.sp) { showOpen = false }
    }
    Spacer(Modifier.height(6.dp))
    if (list.isEmpty()) PT(if (showOpen) "Açık destek talebi yok" else "Yanıtlanan talep yok", 13.sp, Px.Sub)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (o in list) SupportTicket(o, showOpen, open, report) { tick++ }
    }
}

@Composable
private fun SupportTicket(o: JSONObject, open: Boolean, openPlayer: (Long) -> Unit, report: (String, Boolean) -> Unit, changed: () -> Unit) {
    var reply by remember { mutableStateOf("") }
    var images by remember { mutableStateOf<List<ImageBitmap>?>(null) }
    var loading by remember { mutableStateOf(false) }
    val paths = o.optJSONArray("paths")?.length() ?: 0
    var big by remember { mutableStateOf<ImageBitmap?>(null) }
    big?.let { b ->
        Dim({ big = null }) {
            androidx.compose.foundation.Image(b, null, Modifier.fillMaxSize().padding(16.dp), contentScale = ContentScale.Fit)
        }
    }
    Column(Modifier.fillMaxWidth().pxPanel(Px.PanelDark).padding(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PT("#${o.optLong("id")} · ${o.optString("topic")}", 14.sp, Px.Clan, Modifier.weight(1f))
            PT(ts(o.optLong("at")), 11.sp, Px.Sub)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AccountCard(o.optJSONObject("from"), "Gönderen", openPlayer, Modifier.width(220.dp))
            Column(Modifier.weight(1f)) {
                PT(o.optString("body"), 12.sp, Px.Text, maxLines = 12)
                if (paths > 0) {
                    Spacer(Modifier.height(4.dp))
                    val imgs = images
                    if (imgs == null) PxButton(if (loading) "Yükleniyor…" else "$paths Fotoğrafı Göster", color = Px.Blue, height = 30.dp, size = 11.sp, enabled = !loading) {
                        loading = true
                        Support.adminPhotos(o.optLong("id")) { r ->
                            r.onSuccess { urls ->
                                com.zenvex.online.net.Backend.bg {
                                    val out = urls.mapNotNull { u ->
                                        runCatching { java.net.URL(u).openStream().use { android.graphics.BitmapFactory.decodeStream(it) }?.asImageBitmap() }.getOrNull()
                                    }
                                    android.os.Handler(android.os.Looper.getMainLooper()).post { images = out; loading = false }
                                }
                            }.onFailure { loading = false; report(it.message ?: "", false) }
                        }
                    } else Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (imgs.isEmpty()) PT("Fotoğraflar Açılamadı", 11.sp, Px.Hard)
                        // dokununca tam ekran
                        for (b in imgs) androidx.compose.foundation.Image(b, null, Modifier.height(140.dp).width(100.dp).clickable { big = b }, contentScale = ContentScale.Fit)
                    }
                } else if (o.optInt("photos") > 0) {
                    Spacer(Modifier.height(4.dp))
                    PT("${o.optInt("photos")} Fotoğraf Eklenmişti Ama Yüklenemedi", 11.sp, Px.Hard)
                }
            }
        }
        if (open) {
            Spacer(Modifier.height(4.dp))
            Field(reply, { if (it.length <= 2000) reply = it }, "Yanıt (posta olarak gider)", Modifier.fillMaxWidth())
            Spacer(Modifier.height(4.dp))
            PxButton("Yanıtla ve Kapat", color = Px.Green, height = 34.dp, size = 12.sp, enabled = reply.isNotBlank()) {
                Support.adminReply(o.optLong("id"), reply) { r -> r.onSuccess { report(it, true); changed() }.onFailure { report(it.message ?: "", false) } }
            }
        } else PT("Yanıt: ${o.optString("reply")}", 11.sp, Px.Sub, maxLines = 4)
    }
}

/** Yönetici Ekonomi sekmesi (R45): satışlar, sunucunun verdiği altın/elmas, ürün dağılımı, son satın almalar, en zenginler */
@Composable
internal fun AdminEconomyTab(open: (Long) -> Unit, report: (String, Boolean) -> Unit) {
    var d by remember { mutableStateOf<JSONObject?>(null) }
    LaunchedEffect(Unit) {
        com.zenvex.online.net.Backend.rpc("zx_admin_economy", Account.authJson()) { r ->
            r.onSuccess { d = JSONObject(it) }.onFailure { report(it.message ?: "", false) }
        }
    }
    val o = d ?: run { PT("Yükleniyor…", 13.sp, Px.Sub); return }
    fun money(j: JSONObject?) = "${j?.optInt("n") ?: 0} satış · ₺${"%.2f".format(j?.optDouble("try") ?: 0.0).replace('.', ',')}"
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((label, k) in listOf("Son 24 Saat" to "sales_24h", "Son 7 Gün" to "sales_7d", "Tümü" to "sales_all")) {
            Column(Modifier.weight(1f).pxPanel(Px.PanelDark).padding(8.dp)) { PT(label, 11.sp, Px.Sub); PT(money(o.optJSONObject(k)), 14.sp, Px.Clan) }
        }
        val g = o.optJSONObject("grants_24h")
        Column(Modifier.weight(1f).pxPanel(Px.PanelDark).padding(8.dp)) {
            PT("Sunucu Verdi (24 Saat)", 11.sp, Px.Sub)
            PT("${fmtMoney(g?.optLong("gold") ?: 0)} Altın · ${g?.optLong("gems") ?: 0} Elmas", 13.sp, Px.Text)
        }
    }
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            PT("En Zengin 20", 14.sp, Px.Clan)
            for ((i, r) in o.optJSONArray("richest").objs().withIndex()) {
                Row(Modifier.fillMaxWidth().clickable { open(r.optLong("id")) }.padding(vertical = 2.dp)) {
                    PT("${i + 1}. ${r.optString("name")} (${r.optString("server")}, Sv ${r.optInt("level")})", 12.sp, Px.Text, Modifier.weight(1f), maxLines = 1)
                    PT("${fmtMoney(r.optLong("gold"))} · ${r.optLong("gems")}◆", 12.sp, Px.Clan)
                }
            }
        }
        Column(Modifier.weight(1f)) {
            PT("Ürünler", 14.sp, Px.Clan)
            val ps = o.optJSONArray("products").objs()
            if (ps.isEmpty()) PT("Henüz satış yok", 12.sp, Px.Sub)
            for (p in ps) PT("${p.optString("id")}: ${p.optInt("n")} · ₺${"%.2f".format(p.optDouble("try")).replace('.', ',')}", 12.sp, Px.Text)
            Spacer(Modifier.height(6.dp))
            PT("Son Satın Almalar", 14.sp, Px.Clan)
            for (p in o.optJSONArray("recent").objs()) {
                PT("${ts(p.optLong("at"))} · ${p.optString("name")} · ${p.optString("product")}" + if (p.optBoolean("test")) " (test)" else "", 11.sp,
                    if (p.optBoolean("test")) Px.Sub else Px.Text, maxLines = 1)
            }
        }
    }
}
