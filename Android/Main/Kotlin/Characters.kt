package com.zenvex.online.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenvex.online.game.Account
import com.zenvex.online.game.GameSession
import com.zenvex.online.game.Mode
import com.zenvex.online.game.Session
import com.zenvex.online.net.Supa
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import org.json.JSONArray
import org.json.JSONObject

/** Nadirlik rengi ve adı (karakter kartları) */
val RARITY_COL = listOf(Color(0xFFB8C0C8), Color(0xFF5AA8FF), Color(0xFFC07AFF), Color(0xFFFFB43A))
val RARITY_TR = listOf("Sıradan", "Nadir", "Destansı", "Efsanevi")

/**
 * Kart açma: önce son durum sunucuya kaydedilir, zarı sunucu atar (zx_char_pull), sonuç oyuna uygulanır ve kaydedilir.
 * [done] çıkan karakterlerin sırası ve elmas karşılığıyla çağrılır.
 */
object CharPull {
    @Volatile var busy = false
    fun pull(count: Int, done: (results: List<Int>, gems: Int) -> Unit) {
        if (busy) return
        if (!Account.loggedIn || Session.sid.isEmpty()) { Toaster.show("Kart açmak için çevrimiçi olmalısın", false); return }
        busy = true
        GameSession.save(cloud = true) { ok ->
            if (!ok) { busy = false; Toaster.show(if (com.zenvex.online.game.Mode.online) "Sunucuya ulaşılamadı" else "Kayıt yazılamadı, yeniden dene", false); return@save }
            Supa.rpc("zx_char_pull", Account.authJson().put("p_sid", Session.sid).put("p_count", count)) { r ->
                r.onSuccess { s ->
                    val o = JSONObject(s)
                    val res = o.optJSONArray("results") ?: JSONArray()
                    GameSession.cmdNoSave("char_apply", "results" to res, "gems" to o.optInt("gems"), "cost" to o.optInt("cost"))
                    GameSession.save(cloud = true)
                    done(List(res.length()) { res.getInt(it) }, o.optInt("gems"))
                }.onFailure { Toaster.show(it.message ?: "Kart açılamadı", false) }
                busy = false
            }
        }
    }
}

@Composable
fun CharactersScreen(close: () -> Unit) {
    var tick by remember { mutableIntStateOf(0) }
    val data = remember(tick) { GameSession.ui("characters") }
    var reveal by remember { mutableStateOf<Pair<List<Int>, Int>?>(null) }
    CharactersView(data, { tick++ }, close,
        pull = { n -> CharPull.pull(n) { r, g -> reveal = r to g; tick++ } })
    reveal?.let { (r, g) -> CardReveal(r, g, data) { reveal = null } }
}

@Composable
internal fun CharactersView(data: JSONObject, changed: () -> Unit, close: () -> Unit, pull: (Int) -> Unit) {
    val chars = data.optJSONArray("chars").objs()
    var sel by remember { mutableIntStateOf(chars.indexOfFirst { it.optBoolean("selected") }.coerceAtLeast(0)) }
    var odds by remember { mutableStateOf(false) }
    val t = rememberTime()
    ScreenFrame("Karakterler", "profile", close, right = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon("coin", 20.dp, Px.Clan); PT(" ${fmtMoney(data.optLong("gold"))}", 15.sp, Px.Clan)
            Spacer(Modifier.width(10.dp))
            Icon("gem", 20.dp, Color(0xFF7FE0FF)); PT(" ${fmtL(data.optLong("gems"))}", 15.sp, Color(0xFF7FE0FF))
        }
    }, bg = if (UiArt.has(LocalContext.current, "char_bg")) "char_bg" else null) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // sol: dört karakter kartı (kilitliler silüet)
            Column(Modifier.width(430.dp).fillMaxHeight()) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    chars.forEachIndexed { i, c -> CharCard(c, i, i == sel, t, Modifier.weight(1f).fillMaxHeight()) { sel = i } }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    PxButton("1 Kart · ${fmtL(data.optLong("pull_one"))}", Modifier.weight(1f), Px.Blue, icon = "coin", size = 14.sp, height = 42.dp,
                        enabled = data.optLong("gold") >= data.optLong("pull_one") && !CharPull.busy) { pull(1) }
                    PxButton("10 Kart · ${fmtL(data.optLong("pull_ten"))}", Modifier.weight(1.2f), Px.Orange, icon = "coin", size = 14.sp, height = 42.dp,
                        enabled = data.optLong("gold") >= data.optLong("pull_ten") && !CharPull.busy) { pull(10) }
                    PxIcon("info", size = 42.dp) { odds = true }
                }
                PT("10'luk açılış %20 indirimli ve en az bir Nadir garantili.", 11.sp, Px.Sub)
            }
            // sağ: seçili karakterin ayrıntısı
            chars.getOrNull(sel)?.let { c -> CharDetail(c, sel, changed, Modifier.weight(1f).fillMaxHeight()) }
        }
    }
    if (odds) PxDialog("Olasılıklar", { odds = false }, width = 420.dp) {
        val o = data.optJSONArray("odds"); val g = data.optJSONArray("dupe_gems")
        for (i in 0 until 4) Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(14.dp).background(RARITY_COL[i]))
            Spacer(Modifier.width(8.dp))
            PT("${RARITY_TR[i]} · ${chars.getOrNull(i)?.optString("name") ?: ""}", 15.sp, RARITY_COL[i], Modifier.weight(1f))
            PT("%${o?.optInt(i)}", 15.sp)
        }
        Spacer(Modifier.height(6.dp))
        PT("İlk kart karakteri açar, her 25 kart 1 seviye (en çok 10). En üst seviyedeki karakterin kartı elmasa döner: " +
            (0 until 4).joinToString(", ") { "${RARITY_TR[it]} ${g?.optInt(it)}" } + " elmas.", 13.sp, Px.Sub, maxLines = 4)
    }
}

/** Kart: karakter görseli (char_<id>_card) ya da kahraman silüeti; kilitliyse karanlık + kilit; nadirlik renginde kenar */
@Composable
private fun CharCard(c: JSONObject, index: Int, selected: Boolean, t: Float, modifier: Modifier, onClick: () -> Unit) {
    val r = c.optInt("rarity").coerceIn(0, 3)
    val col = RARITY_COL[r]
    val locked = !c.optBoolean("unlocked")
    Box(modifier.clip(RoundedCornerShape(6.dp)).background(Brush.verticalGradient(listOf(col.copy(alpha = if (locked) 0.08f else 0.28f), Color(0xF0101014))))
        .border(if (selected) 3.dp else 1.5.dp, col.copy(alpha = if (selected) 0.6f + 0.4f * sin(t * 3f) else 0.5f), RoundedCornerShape(6.dp))
        .clickable { onClick() }) {
        val art = "char_${c.optString("id")}_card"
        if (UiArt.has(LocalContext.current, art)) ArtImage(art, Modifier.fillMaxSize().padding(4.dp), silhouette = locked)
        else Box(Modifier.fillMaxSize().padding(top = 18.dp, bottom = 40.dp)) { HeroSprite(index, 0, t + r, !locked, actor = "card$index") }
        if (locked) Icon("lock", 30.dp, Color(0xCCFFFFFF), Modifier.align(Alignment.Center))
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0xC0000000)).padding(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            PT(c.optString("name"), 14.sp, col)
            PT(if (locked) RARITY_TR[r] else "Sv ${c.optInt("level")}", 11.sp, Px.Sub)
        }
    }
}

@Composable
private fun CharDetail(c: JSONObject, i: Int, changed: () -> Unit, modifier: Modifier) {
    val r = c.optInt("rarity").coerceIn(0, 3)
    val col = RARITY_COL[r]
    val locked = !c.optBoolean("unlocked")
    val lv = c.optInt("level")
    Column(modifier.pxPanel().padding(12.dp).verticalScroll(rememberScrollState())) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                PT(c.optString("name").uppercase(), 26.sp, col, outline = true)
                PT("${RARITY_TR[r]} · ${c.optString("class")}", 14.sp, Px.Text)
            }
            when {
                locked -> PT("Kilitli: ilk kartı bul", 14.sp, Px.Orange)
                c.optBoolean("selected") -> PT("Seçili", 16.sp, Px.Name)
                else -> PxButton("Seç", color = Px.Green, size = 16.sp, height = 40.dp) {
                    val res = GameSession.cmd("select_char", "i" to i); Toaster.show(res.msg, res.ok); changed()
                }
            }
        }
        PT(c.optString("desc"), 13.sp, Px.Sub, maxLines = 3)
        Spacer(Modifier.height(4.dp))
        // V20 karakter kimliği: bu seviyedeki değerler (yanında 10. seviyedeki)
        val st = c.optJSONArray("stats")
        val stMax = c.optJSONArray("stats_max")
        if (st != null && st.length() > 0) {
            @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (k in 0 until st.length()) {
                    val e = st.getJSONArray(k)
                    val mx = stMax?.optJSONArray(k)?.optString(1).orEmpty()
                    Row(Modifier.background(Color(0x40000000)).padding(horizontal = 6.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        PT(e.optString(0) + " ", 11.sp, Px.Sub)
                        PT(e.optString(1), 12.sp, col)
                        if (lv < 10 && mx.isNotEmpty() && mx != e.optString(1)) PT(" → $mx", 10.sp, Px.Sub)
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        // kart ilerlemesi
        val cards = c.optInt("cards"); val per = c.optInt("per_level", 25)
        val into = if (cards == 0) 0 else (cards - 1) % per
        PT(if (lv >= 10) "En Üst Seviye · Fazla kartlar elmasa döner" else if (locked) "0 Kart" else "Sv $lv → ${lv + 1}: $into / $per kart",
            13.sp, col)
        PxBar(if (lv >= 10) 1f else into / per.toFloat(), col, Modifier.fillMaxWidth(), 10.dp)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().background(Color(0x332A2040)).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon("magic", 26.dp, col)
            Spacer(Modifier.width(8.dp))
            Column { PT(c.optString("ability"), 16.sp, Color.White); PT(c.optString("ability_desc"), 12.sp, Px.Sub, maxLines = 2) }
        }
        // günlük karakter görevi
        val d = c.optJSONObject("daily") ?: JSONObject()
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth().background(Px.Row).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon("quest", 24.dp, Px.Clan)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                PT("Günlük Görev: ${c.optString("name")} ile ${d.optInt("goal")} zombi öldür", 13.sp, Px.Text, maxLines = 2)
                PxBar(d.optInt("kills") / d.optInt("goal", 1).toFloat(), Px.Clan, Modifier.fillMaxWidth(), 8.dp)
            }
            Spacer(Modifier.width(8.dp))
            when {
                d.optBoolean("claimed") -> PT("Alındı", 13.sp, Px.Name)
                d.optInt("kills") >= d.optInt("goal", 40) -> PxButton("1 Kart Al", color = Px.Orange, size = 13.sp, height = 34.dp) {
                    val res = GameSession.cmd("char_daily_claim", "i" to i); Toaster.show(res.msg, res.ok); changed()
                }
                else -> PT("${d.optInt("kills")}/${d.optInt("goal")}", 13.sp, Px.Sub)
            }
        }
        Spacer(Modifier.height(6.dp))
        val perks = c.optJSONArray("perks")
        for (k in 0 until (perks?.length() ?: 0)) {
            val on = k < lv
            Row(Modifier.fillMaxWidth().padding(vertical = 1.dp).background(if (on) Color(0xFF2E2A3A) else Px.Row).padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically) {
                LevelBadge(k + 1, size = 24.dp)
                Spacer(Modifier.width(8.dp))
                PT(perks!!.getString(k), 13.sp, if (on) Px.Text else Px.Sub, Modifier.weight(1f), maxLines = 2)
                if (on) Icon("check", 16.dp, Px.Name) else Icon("lock", 14.dp, Px.Sub)
            }
        }
    }
}

/** Kart açılışı: kartlar sırayla düşer, nadirlik renginde ışık sütunu ve parıltılarla döner */
@Composable
private fun CardReveal(results: List<Int>, gems: Int, data: JSONObject, close: () -> Unit) {
    val chars = data.optJSONArray("chars").objs()
    val t = rememberTime()
    val shown = remember { Animatable(0f) }
    LaunchedEffect(results) { shown.animateTo(results.size.toFloat(), tween(450 * results.size)) }
    Box(Modifier.fillMaxSize().background(Color(0xF0050407)).clickable(remember { MutableInteractionSource() }, null) {
        if (shown.value >= results.size) close()
    }, contentAlignment = Alignment.Center) {
        val best = results.maxOrNull() ?: 0
        Canvas(Modifier.fillMaxSize()) {
            val c = center
            for (k in 0 until 14) {
                val a = (k / 14f) * 2 * PI.toFloat() + t * 0.3f
                drawLine(RARITY_COL[best].copy(alpha = 0.18f), c, Offset(c.x + cos(a) * size.maxDimension, c.y + sin(a) * size.maxDimension), 30f)
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                results.forEachIndexed { k, r ->
                    val p = (shown.value - k).coerceIn(0f, 1f)
                    val c = chars.getOrNull(r) ?: JSONObject()
                    Box(Modifier.width(if (results.size > 5) 92.dp else 150.dp).aspectRatio(0.72f).graphicsLayer {
                        alpha = p; rotationY = (1f - p) * 180f; translationY = (1f - p) * -120f; scaleX = 0.6f + 0.4f * p; scaleY = 0.6f + 0.4f * p
                    }.clip(RoundedCornerShape(6.dp)).background(Brush.verticalGradient(listOf(RARITY_COL[r].copy(alpha = 0.55f), Color(0xFF0E0C12))))
                        .border(2.dp, RARITY_COL[r], RoundedCornerShape(6.dp)), contentAlignment = Alignment.Center) {
                        val art = "char_${c.optString("id")}_card"
                        if (UiArt.has(LocalContext.current, art)) ArtImage(art, Modifier.fillMaxSize().padding(4.dp))
                        else Box(Modifier.fillMaxSize().padding(bottom = 26.dp)) { HeroSprite(r, 0, t, true, actor = "pull$k") }
                        PT(c.optString("name"), 12.sp, RARITY_COL[r], Modifier.align(Alignment.BottomCenter).padding(4.dp))
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            if (shown.value >= results.size) {
                PT(if (gems > 0) "+$gems Elmas (en üst seviyedeki karakterlerden)" else "Kartlar karakterlerine eklendi!", 16.sp, Px.Clan)
                PT("Kapatmak için dokun", 12.sp, Px.Sub)
            }
        }
    }
}

// =========================================================================== profil fotoğrafları
/** Profil fotoğrafı: atlas görseli + kadraj (üstten alınan yükseklik oranı; insanlarda baş-omuz). */
/** [pick]: seçilebilir mi (yalnız NPC görselleri; eski kahraman/asker/köpek/zombi resimleri sunucudaki sıra numaraları bozulmasın diye listede kalır) */
data class AvatarDef(val key: String, val name: String, val crop: Float, val pick: Boolean = true,
                     /** yüz merkezi (görsel pikseli) ve kare kırpma kenarı: hepsi aynı oranda baş + omuz gösterir */
                     val fx: Float = -1f, val fy: Float = -1f, val side: Float = 42f,
                     /** 3B model portresi (Model3D adı); doluysa eski görsel yerine bu kullanılır */
                     val model: String = "")

val AVATARS = listOf(
    AvatarDef("l/kaan/0_0", "Savaşçı", 0.42f, false),
    AvatarDef("npc/merchant", "Tüccar", 0.4f, fx = 51f, fy = 29f, model = "npc_marco"), AvatarDef("npc/quest", "Görevci", 0.4f, fx = 24f, fy = 21f, model = "npc_silas"),
    AvatarDef("npc/doctor", "Doktor", 0.4f, fx = 37f, fy = 16f, model = "npc_elena"),
    AvatarDef("npc/mechanic", "Tamirci", 0.4f, fx = 29f, fy = 18f, model = "npc_viktor"), AvatarDef("npc/trainer", "Eğitmen", 0.4f, fx = 37f, fy = 16f, model = "npc_jack"),
    AvatarDef("npc/soldier", "Muhafız", 0.4f, false),
    AvatarDef("p/dog0/idle_0_0", "Yavru Köpek", 1f, false), AvatarDef("p/dog5/idle_0_0", "Kurt Köpeği", 1f, false), AvatarDef("p/dog10/idle_0_0", "Alfa", 1f, false),
    AvatarDef("z/walker/idle_0_0", "Aylak", 0.5f, false), AvatarDef("z/runner/idle_0_0", "Koşucu", 0.5f, false), AvatarDef("z/toxic/idle_0_0", "Zehirli", 0.5f, false),
    AvatarDef("z/dark/idle_0_0", "Karanlık", 0.5f, false), AvatarDef("z/dog/idle_0_0", "Kuduz", 1f, false), AvatarDef("z/titan/idle_0_0", "Titan", 0.45f, false),
    AvatarDef("npc/wizard", "Büyücü Aldric", 0.4f, fx = 30f, fy = 20f, model = "npc_aldric"),
)

// =========================================================================== cihazdan fotoğraf
/** Sunucudaki base64 WebP profil fotoğraflarının çözülmüş hali (aynı fotoğraf her satırda yeniden çözülmesin). */
object PhotoCache {
    private val cache = android.util.LruCache<Int, ImageBitmap>(64)

    // ---- hesap kimliğiyle fotoğraf: sohbet, arkadaş, klan, sıralama listeleri yalnız resim numarasını taşır; fotoğraf
    // buradan (zx_photos, toplu) alınır ve 3 dakikada bir tazelenir. Kendi fotoğrafın değişince hemen güncellenir.
    private val byId = androidx.compose.runtime.mutableStateMapOf<Long, String>()
    private val fetchedAt = HashMap<Long, Long>()
    private val queue = LinkedHashSet<Long>()
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private var scheduled = false

    /** Hesabın fotoğrafı ("" = yok ya da henüz gelmedi; gelince çağıran ekran yeniden çizilir) */
    fun of(id: Long): String {
        if (id < 0) return ""
        val now = android.os.SystemClock.elapsedRealtime()
        if ((fetchedAt[id] ?: -1L) < 0 || now - fetchedAt[id]!! > 180_000) request(id)
        return byId[id].orEmpty()
    }

    fun put(id: Long, b64: String) {
        if (id < 0) return
        byId[id] = b64.takeIf { it != "null" }.orEmpty()
        fetchedAt[id] = android.os.SystemClock.elapsedRealtime()
    }

    private fun request(id: Long) {
        fetchedAt[id] = android.os.SystemClock.elapsedRealtime()
        queue += id
        if (scheduled) return
        scheduled = true
        main.postDelayed({
            scheduled = false
            val ids = queue.take(50); queue.removeAll(ids.toSet())
            if (ids.isEmpty()) return@postDelayed
            com.zenvex.online.net.Supa.rpc("zx_photos", org.json.JSONObject().put("p_ids", org.json.JSONArray(ids))) { r ->
                r.onSuccess { s ->
                    val o = runCatching { org.json.JSONObject(s) }.getOrNull() ?: return@onSuccess
                    for (i in ids) byId[i] = o.optString(i.toString())
                }.onFailure { for (i in ids) fetchedAt[i] = android.os.SystemClock.elapsedRealtime() - 150_000 }
                if (queue.isNotEmpty()) request(queue.first())
            }
        }, 150)
    }

    fun get(b64: String): ImageBitmap? {
        if (b64.isEmpty() || b64 == "null") return null
        cache.get(b64.hashCode())?.let { return it }
        return runCatching {
            val bytes = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }.getOrNull()?.also { cache.put(b64.hashCode(), it) }
    }

    /** Seçilen görseli ortadan kare kırpar, 96×96'ya küçültür, WebP olarak sıkıştırır (sunucu sınırı 20.000 karakter). */
    fun encode(ctx: android.content.Context, uri: android.net.Uri): String? = runCatching {
        val cr = ctx.contentResolver
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 192) sample *= 2
        val src = cr.openInputStream(uri)?.use {
            android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null
        val side = minOf(src.width, src.height)
        val sq = android.graphics.Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
        val out = android.graphics.Bitmap.createScaledBitmap(sq, 96, 96, true)
        val fmt = if (android.os.Build.VERSION.SDK_INT >= 30) android.graphics.Bitmap.CompressFormat.WEBP_LOSSY
                  else @Suppress("DEPRECATION") android.graphics.Bitmap.CompressFormat.WEBP
        var q = 85
        var b64: String
        do {
            val bo = java.io.ByteArrayOutputStream()
            out.compress(fmt, q, bo)
            b64 = android.util.Base64.encodeToString(bo.toByteArray(), android.util.Base64.NO_WRAP)
            q -= 15
        } while (b64.length >= 19000 && q >= 30)
        b64
    }.getOrNull()
}

// =========================================================================== çerçeveler
/** Çerçeve: kimlik, ad, açılma koşulu metni. Açık olanlar profildeki "frames" listesinden (sunucu _zx_frames ile denetler). */
data class FrameDef(val id: String, val name: String, val need: String)

/** V11: şimdilik yalnız bu çerçeveler (sunucu _zx_frames ile doğrular) */
val FRAMES = listOf(
    FrameDef("", "Demir", "Herkes"),
    FrameDef("lv10", "Bronz Savaşçı", "Seviye 10"),
    FrameDef("lv25", "Gümüş Muhafız", "Seviye 25"),
    FrameDef("lv50", "Efsanevi Alev", "Seviye 50"),
    FrameDef("season1", "Sezon #1", "Sezon #1 Bileti"),
    FrameDef("blood", "Kanlı Ay", "Kanlı Ay Etkinliğinde İlk 10"),
) + (2..13).map { FrameDef("season$it", "Sezon #$it", "Sezon #$it Bileti") }

/** Seçim listesi: gelecek ve kaçırılmış sezonların çerçeveleri gösterilmez, yalnız açık olanlar ve şu anki sezonunki */
fun visibleFrames(p: JSONObject, season: Int) =
    FRAMES.filter { com.zenvex.online.game.Seasons.number(it.id).let { n -> n <= 1 || n == season } || frameUnlocked(it.id, p) }

fun frameUnlocked(id: String, p: JSONObject): Boolean {
    if (id.isEmpty()) return true
    val a = p.optJSONArray("frames") ?: return when (id) { "lv10" -> p.optInt("level") >= 10; "lv25" -> p.optInt("level") >= 25; "lv50" -> p.optInt("level") >= 50; else -> false }
    return (0 until a.length()).any { a.optString(it) == id }
}

/**
 * Profil fotoğrafı + efektli çerçeve (çizim tamamen kodla, bkz. drawFrame). NPC resimleri yüz merkezli kırpılır.
 */
@Composable
fun ProfileAvatar(avatar: Int, frame: String, size: Dp, modifier: Modifier = Modifier, photo: String = "", account: Long = -1) {
    val ctx = LocalContext.current
    // fotoğraf verilmediyse hesap kimliğinden (listeler, sohbet); kendi hesabında her zaman güncel profil
    val ph = photo.takeIf { it.isNotEmpty() && it != "null" }
        ?: if (account >= 0 && account == Account.id.value) Account.profile.value.optString("photo").takeIf { it != "null" }.orEmpty()
        else PhotoCache.of(account)
    // kaldırılan resimler (kahraman, asker, köpek, zombi) Tüccar olarak görünür
    // V21: resim seçilmediyse (varsayılan) oyundaki karakterin portresi: oyunda sol üstte görünenle lobi aynı olur (eskiden Tüccar çıkıyordu)
    val heroIdx = remember(avatar) { runCatching { GameSession.ui("profile").optInt("character") }.getOrDefault(0) }
    val def = AVATARS.getOrNull(avatar)?.takeIf { it.pick }
        ?: AvatarDef("hero", "Karakter", 0.4f, model = com.zenvex.online.game.Model3D.CHARS.getOrElse(heroIdx) { "kael" })
    val img = remember(def.key) { SpriteCache.get(ctx, def.key) }
    val pic = remember(ph) { PhotoCache.get(ph) }
    val port = if (def.model.isNotEmpty() && pic == null) rememberPortrait(def.model) else null
    val t = rememberTime()
    // çizilmiş çerçeve görseli (Interface/frame_<id>.png) varsa o; yoksa kodla
    val art = remember(frame) { UiArt.image(ctx, "frame_" + frame.ifEmpty { "iron" }) }
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        val inner = size * 0.8f
        Box(Modifier.size(inner).clip(RoundedCornerShape(4.dp)).background(Brush.verticalGradient(listOf(Color(0xFF3A4A5A), Color(0xFF151A22))))) {
            if (pic != null) Canvas(Modifier.fillMaxSize()) {
                drawImage(pic, IntOffset.Zero, IntSize(pic.width, pic.height), IntOffset.Zero,
                    IntSize(this.size.width.toInt(), this.size.height.toInt()), filterQuality = FilterQuality.Low)
            }
            else if (port != null) Canvas(Modifier.fillMaxSize()) {
                drawImage(port, IntOffset.Zero, IntSize(port.width, port.height), IntOffset.Zero,
                    IntSize(this.size.width.toInt(), this.size.height.toInt()), filterQuality = FilterQuality.Medium)
            }
            else if (img != null && def.fx >= 0f) Canvas(Modifier.fillMaxSize()) {
                // yüz merkezli kare: yüz biraz yukarıda, baş ve omuzlar görünür (tüm NPC'ler aynı oranda)
                val side = def.side.coerceAtMost(minOf(img.width, img.height).toFloat())
                val sx = (def.fx - side / 2).coerceIn(0f, img.width - side).toInt()
                val sy = (def.fy - side * 0.42f).coerceIn(0f, img.height - side).toInt()
                drawImage(img, IntOffset(sx, sy), IntSize(side.toInt(), side.toInt()), IntOffset.Zero,
                    IntSize(this.size.width.toInt(), this.size.height.toInt()), filterQuality = FilterQuality.None)
            }
            else if (img != null) Canvas(Modifier.fillMaxSize()) {
                val srcH = (img.height * def.crop).toInt().coerceAtLeast(1)
                val k = minOf(this.size.width / img.width, this.size.height / srcH) * (if (def.crop < 1f) 1.35f else 0.95f)
                val dw = img.width * k; val dh = srcH * k
                drawImage(img, IntOffset.Zero, IntSize(img.width, srcH),
                    IntOffset(((this.size.width - dw) / 2).toInt(), if (def.crop < 1f) 0 else ((this.size.height - dh) / 2).toInt()),
                    IntSize(dw.toInt(), dh.toInt()), filterQuality = FilterQuality.None)
            }
        }
        Canvas(Modifier.size(size)) { drawFrame(frame, t, art) }
    }
}

/** 3×5 piksel rakam ve harf (çerçeve rozetleri) */
private val PIX_GLYPH = mapOf(
    '0' to "111101101101111", '1' to "010110010010111", '2' to "111001111100111", '3' to "111001111001111",
    '4' to "101101111001001", '5' to "111100111001111", '6' to "111100111101111", '7' to "111001010010010", '8' to "111101111101111",
    '9' to "111101111001111",
    'S' to "011100010001110", '#' to "101111101111101",
)

private fun androidx.compose.ui.graphics.drawscope.DrawScope.pixText(s: String, cx: Float, cy: Float, px: Float, color: Color, shadow: Color = Color(0xE0100C08)) {
    val w = s.length * 4 * px - px
    var x0 = cx - w / 2
    val y0 = cy - 2.5f * px
    for (ch in s) {
        val g = PIX_GLYPH[ch] ?: "000000000000000"
        for (i in 0 until 15) if (g[i] == '1') {
            val x = x0 + (i % 3) * px; val y = y0 + (i / 3) * px
            drawRect(shadow, Offset(x + px * 0.6f, y + px * 0.6f), Size(px, px))
            drawRect(color, Offset(x, y), Size(px, px))
        }
        x0 += 4 * px
    }
}

/**
 * Çerçeveler (animasyonlu): metal bant + eğim çizgileri + çerçeveye özel efekt.
 * [art] varsa (çizilmiş çerçeve görseli) bant ve süsler yerine o çizilir; hareketli efektler ve rozet yine kodla üstüne gelir.
 * Görsel kutunun 1.25 katıdır (dışa taşan taç/alev/diken payı), ortası boş.
 *  - Demir: sade koyu demir, perçinler
 *  - Sv 10 Bronz Savaşçı: bronz, perçinler, bant boyunca dolaşan ışık, "10" kalkan rozeti
 *  - Sv 25 Gümüş Muhafız: gümüş, köşelerde nabız gibi parlayan safirler, yanlarda kanatlar, dolaşan yıldızlar, "25"
 *  - Sv 50 Efsanevi Alev: kalın altın, tepede yakutlu taç, üst ve yanlardan yükselen alevler ve kıvılcımlar, "50"
 *  - Sezon #1: koyu çelik, neon camgöbeği iç hat ve mor dış ışıma, bant boyunca kuyruklu enerji topu, "S1"
 *  - Kanlı Ay: kızıl demir, dış dikenler, tepede nabız gibi atan kanlı ay ve kanat çırpan yarasalar, yanlardan süzülen kan damlaları
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawFrame(frame: String, t: Float, art: ImageBitmap? = null) {
    val w = size.width
    val s = w * 0.1f
    val dark = Color(0xFF0E0B08)
    /** gövde: görsel varsa o (en yakın komşu, taşma payıyla), yoksa kodla çizilen bant */
    fun base(code: () -> Unit) {
        if (art == null) { code(); return }
        val o = -w * 0.125f; val d = w * 1.25f
        // piksel sanat (küçük ızgara) en yakın komşu; ince detaylı (hd, büyük) görsel yumuşak ölçeklenir
        drawImage(art, IntOffset.Zero, IntSize(art.width, art.height), IntOffset(o.toInt(), o.toInt()), IntSize(d.toInt(), d.toInt()),
            filterQuality = if (art.width > 200) FilterQuality.Medium else FilterQuality.None)
    }
    /** yalnız kodla çizilen çerçevede olan sabit süs (görselde zaten var) */
    fun deco(code: () -> Unit) { if (art == null) code() }
    fun edge(u: Float, inset: Float = s * 0.5f): Offset {
        val p = ((u % 1f) + 1f) % 1f * 4f; val e = w - inset * 2
        return when (p.toInt()) {
            0 -> Offset(inset + e * p, inset); 1 -> Offset(w - inset, inset + e * (p - 1))
            2 -> Offset(w - inset - e * (p - 2), w - inset); else -> Offset(inset, w - inset - e * (p - 3))
        }
    }
    fun band(hi: Color, mid: Color, lo: Color, th: Float = s) {
        drawRect(Brush.linearGradient(listOf(hi, mid, lo), Offset(0f, 0f), Offset(w, w)), Offset(th / 2, th / 2), Size(w - th, w - th), style = Stroke(th))
        drawRect(dark, Offset.Zero, Size(w, w), style = Stroke(s * 0.22f))
        drawRect(dark, Offset(th, th), Size(w - th * 2, w - th * 2), style = Stroke(s * 0.16f))
        // eğim: üst/sol açık, alt/sağ koyu ince çizgi
        drawLine(Color.White.copy(alpha = 0.45f), Offset(s * 0.25f, s * 0.25f), Offset(w - s * 0.25f, s * 0.25f), s * 0.1f)
        drawLine(Color.White.copy(alpha = 0.3f), Offset(s * 0.25f, s * 0.25f), Offset(s * 0.25f, w - s * 0.25f), s * 0.1f)
        drawLine(Color.Black.copy(alpha = 0.35f), Offset(s * 0.25f, w - s * 0.25f), Offset(w - s * 0.25f, w - s * 0.25f), s * 0.1f)
        drawLine(Color.Black.copy(alpha = 0.3f), Offset(w - s * 0.25f, s * 0.25f), Offset(w - s * 0.25f, w - s * 0.25f), s * 0.1f)
    }
    fun rivet(c: Offset, r: Float, col: Color) {
        drawCircle(dark, r * 1.25f, c)
        drawCircle(col, r, c)
        drawCircle(Color.White.copy(alpha = 0.7f), r * 0.35f, Offset(c.x - r * 0.3f, c.y - r * 0.3f))
    }
    fun glow(c: Offset, r: Float, col: Color, a: Float) = drawCircle(Brush.radialGradient(listOf(col.copy(alpha = a), Color.Transparent), c, r), r, c)
    fun sparkle(c: Offset, r: Float, col: Color) {
        drawRect(col, Offset(c.x - r * 0.18f, c.y - r), Size(r * 0.36f, r * 2))
        drawRect(col, Offset(c.x - r, c.y - r * 0.18f), Size(r * 2, r * 0.36f))
    }
    fun badge(text: String, fill: Color, rim: Color, txt: Color) {
        val bw = s * 3.4f; val bh = s * 1.7f
        val cx = w / 2; val cy = w - s * 0.55f
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(cx - bw / 2, cy - bh / 2); lineTo(cx + bw / 2, cy - bh / 2); lineTo(cx + bw / 2, cy + bh * 0.2f)
            lineTo(cx, cy + bh / 2 + s * 0.2f); lineTo(cx - bw / 2, cy + bh * 0.2f); close()
        }
        drawPath(path, dark, style = Stroke(s * 0.45f))
        drawPath(path, Brush.verticalGradient(listOf(rim, fill), cy - bh / 2, cy + bh / 2))
        drawPath(path, rim, style = Stroke(s * 0.12f))
        pixText(text, cx, cy - s * 0.05f, s * 0.24f, txt)
    }
    fun fract(v: Float) = ((v % 1f) + 1f) % 1f
    val corners = listOf(Offset(s * 0.5f, s * 0.5f), Offset(w - s * 0.5f, s * 0.5f), Offset(s * 0.5f, w - s * 0.5f), Offset(w - s * 0.5f, w - s * 0.5f))
    val seasonNo = com.zenvex.online.game.Seasons.number(frame)
    when (if (seasonNo > 0) "season" else frame) {
        "lv10" -> {
            base { band(Color(0xFFF6C08A), Color(0xFFB8733A), Color(0xFF5A2E12)) }
            deco {
                corners.forEach { rivet(it, s * 0.32f, Color(0xFFD08A4A)) }
                for (u in listOf(0.125f, 0.375f, 0.625f, 0.875f)) rivet(edge(u), s * 0.2f, Color(0xFFC07A3A))
            }
            val c = edge(t * 0.18f)
            glow(c, s * 1.6f, Color(0xFFFFE0B0), 0.75f)
            badge("10", Color(0xFF8A4A1E), Color(0xFFF2B27A), Color(0xFFFFF0D8))
        }
        "lv25" -> {
            base { band(Color(0xFFFFFFFF), Color(0xFFC8D0DA), Color(0xFF5E6878)) }
            // tepede safirli gümüş arma
            run {
                val cx = w / 2; val cy = s * 0.45f; val r = s * 1.15f
                val crest = androidx.compose.ui.graphics.Path().apply {
                    moveTo(cx - r * 1.3f, cy - r * 0.3f); lineTo(cx + r * 1.3f, cy - r * 0.3f); lineTo(cx + r * 0.9f, cy + r * 0.55f)
                    lineTo(cx, cy + r * 0.9f); lineTo(cx - r * 0.9f, cy + r * 0.55f); close()
                }
                deco {
                    drawPath(crest, dark, style = Stroke(s * 0.3f))
                    drawPath(crest, Brush.verticalGradient(listOf(Color.White, Color(0xFF8A96A6)), cy - r * 0.3f, cy + r * 0.9f))
                }
                glow(Offset(cx, cy + r * 0.2f), s * 1.4f, Color(0xFF5AA8FF), 0.5f + 0.3f * sin(t * 3f))
                deco {
                    drawCircle(dark, r * 0.42f, Offset(cx, cy + r * 0.2f))
                    drawCircle(Brush.radialGradient(listOf(Color(0xFFBFE4FF), Color(0xFF2A6AE0)), Offset(cx - r * 0.1f, cy + r * 0.1f), r * 0.4f), r * 0.34f, Offset(cx, cy + r * 0.2f))
                }
            }
            val pulse = 0.5f + 0.5f * sin(t * 3f)
            corners.forEach { c ->
                glow(c, s * (1.4f + 0.5f * pulse), Color(0xFF5AA8FF), 0.55f + 0.35f * pulse)
                deco {
                    val r = s * 0.55f
                    val path = androidx.compose.ui.graphics.Path().apply { moveTo(c.x, c.y - r); lineTo(c.x + r * 0.8f, c.y); lineTo(c.x, c.y + r); lineTo(c.x - r * 0.8f, c.y); close() }
                    drawPath(path, dark, style = Stroke(s * 0.2f))
                    drawPath(path, Brush.linearGradient(listOf(Color(0xFFBFE4FF), Color(0xFF2A6AE0)), Offset(c.x - r, c.y - r), Offset(c.x + r, c.y + r)))
                    drawRect(Color.White, Offset(c.x - r * 0.3f, c.y - r * 0.5f), Size(r * 0.25f, r * 0.25f))
                }
            }
            for (k in 0..1) sparkle(edge(t * 0.12f + k * 0.5f), s * (0.45f + 0.15f * sin(t * 8f + k)), Color.White.copy(alpha = 0.95f))
            badge("25", Color(0xFF6A7686), Color(0xFFF2F6FA), Color.White)
        }
        "lv50" -> {
            // alevler bandın arkasında: üst kenar ve yanların üst yarısı, yukarı doğru titreyerek
            val n = 16
            for (k in 0 until n) {
                val u = (k + 0.5f) / n
                val c = if (u < 0.5f) Offset(s * 0.5f + (w - s) * (u * 2f), s * 0.3f)
                        else { val v = (u - 0.5f) * 2f; if (k % 2 == 0) Offset(s * 0.3f, s + v * w * 0.45f) else Offset(w - s * 0.3f, s + v * w * 0.45f) }
                val fl = 0.65f + 0.35f * sin(t * 11f + k * 2.3f) * sin(t * 7f + k)
                val h = s * (1.5f + 0.9f * fl)
                val path = androidx.compose.ui.graphics.Path().apply {
                    moveTo(c.x - s * 0.55f, c.y + s * 0.3f)
                    quadraticTo(c.x - s * 0.5f, c.y - h * 0.5f, c.x + sin(t * 6f + k) * s * 0.3f, c.y - h)
                    quadraticTo(c.x + s * 0.5f, c.y - h * 0.5f, c.x + s * 0.55f, c.y + s * 0.3f); close()
                }
                drawPath(path, Brush.verticalGradient(listOf(Color(0x00FF3A10), Color(0xFFFF5A1F), Color(0xFFFFC040), Color(0xFFFFF4B0)), c.y - h, c.y + s * 0.3f))
            }
            base { band(Color(0xFFFFF4B0), Color(0xFFFFC83A), Color(0xFF8A4A08), s * 1.1f) }
            // köşe süsleri
            if (art == null) corners.forEach { c ->
                val r = s * 0.7f
                val path = androidx.compose.ui.graphics.Path().apply { moveTo(c.x, c.y - r); lineTo(c.x + r, c.y); lineTo(c.x, c.y + r); lineTo(c.x - r, c.y); close() }
                drawPath(path, dark, style = Stroke(s * 0.2f)); drawPath(path, Color(0xFFFFD860))
                drawCircle(Color(0xFFE0302A), r * 0.35f, c); drawCircle(Color.White.copy(alpha = 0.8f), r * 0.12f, Offset(c.x - r * 0.12f, c.y - r * 0.12f))
            }
            // taç
            val cx = w / 2; val cy = s * 0.2f; val cw = s * 3.2f; val ch = s * 1.6f
            val crown = androidx.compose.ui.graphics.Path().apply {
                moveTo(cx - cw / 2, cy + ch * 0.5f); lineTo(cx - cw / 2, cy - ch * 0.3f); lineTo(cx - cw / 4, cy + ch * 0.05f)
                lineTo(cx, cy - ch * 0.55f); lineTo(cx + cw / 4, cy + ch * 0.05f); lineTo(cx + cw / 2, cy - ch * 0.3f); lineTo(cx + cw / 2, cy + ch * 0.5f); close()
            }
            glow(Offset(cx, cy), s * 2.4f, Color(0xFFFFD860), 0.45f + 0.25f * sin(t * 4f))
            deco {
                drawPath(crown, dark, style = Stroke(s * 0.3f))
                drawPath(crown, Brush.verticalGradient(listOf(Color(0xFFFFF4B0), Color(0xFFE0A020)), cy - ch * 0.55f, cy + ch * 0.5f))
                drawCircle(Color(0xFFE0302A), s * 0.28f, Offset(cx, cy + ch * 0.12f))
            }
            // yükselen kıvılcımlar
            for (k in 0 until 7) {
                val ph = fract(t * 0.55f + k * 0.29f)
                val x = w * (0.08f + 0.84f * ((k * 0.618f) % 1f)) + sin(t * 3f + k) * s * 0.4f
                val y = s * 1.2f - ph * s * 3.5f + w * 0.2f * ((k % 3) / 3f)
                drawRect(Color(0xFFFFE07A).copy(alpha = (1f - ph) * 0.9f), Offset(x, y), Size(s * 0.22f, s * 0.22f))
            }
            badge("50", Color(0xFFA8640C), Color(0xFFFFE07A), Color(0xFFFFF8E0))
        }
        "season" -> {
            // sezon renkleri: dış ışıma ve kuyruk ana renk, iç hat ve köşe taşları vurgu rengi
            val th = com.zenvex.online.game.Seasons.theme(seasonNo)
            val sMain = Color(th.color or 0xFF000000.toInt()); val sAcc = Color(th.accent or 0xFF000000.toInt())
            val pulse = 0.5f + 0.5f * sin(t * 2.6f)
            drawRect(sMain.copy(alpha = 0.25f + 0.25f * pulse), Offset(-s * 0.15f, -s * 0.15f), Size(w + s * 0.3f, w + s * 0.3f), style = Stroke(s * 0.5f))
            base { band(Color(0xFF4A5068), Color(0xFF242836), Color(0xFF0E1018)) }
            drawRect(sAcc.copy(alpha = 0.55f + 0.45f * pulse), Offset(s * 0.95f, s * 0.95f), Size(w - s * 1.9f, w - s * 1.9f), style = Stroke(s * 0.14f))
            // kuyruklu enerji topu
            for (i in 0 until 14) {
                val c = edge(t * 0.22f - i * 0.009f)
                val a = 1f - i / 14f
                drawCircle(androidx.compose.ui.graphics.lerp(Color(0xFFE8FFFF), sMain, i / 14f).copy(alpha = a), s * 0.38f * (1f - i / 20f), c)
            }
            glow(edge(t * 0.22f), s * 1.5f, sAcc, 0.7f)
            if (art == null) corners.forEach { c ->
                val r = s * 0.4f
                val hex = androidx.compose.ui.graphics.Path().apply {
                    for (k in 0 until 6) { val a = k * PI.toFloat() / 3f; val p = Offset(c.x + cos(a) * r, c.y + sin(a) * r); if (k == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }; close()
                }
                drawPath(hex, dark, style = Stroke(s * 0.15f)); drawPath(hex, Color(0xFF8A90A8))
                drawCircle(sAcc.copy(alpha = 0.6f + 0.4f * pulse), r * 0.35f, c)
            }
            badge("S$seasonNo", Color(0xFF1A1630), sMain, sAcc)
        }
        "blood" -> {
            val pulse = 0.5f + 0.5f * sin(t * 2.2f)
            drawRect(Color(0xFFFF2020).copy(alpha = 0.18f + 0.22f * pulse), Offset(-s * 0.2f, -s * 0.2f), Size(w + s * 0.4f, w + s * 0.4f), style = Stroke(s * 0.6f))
            // dikenler (dışa doğru)
            val nT = 20
            if (art == null) for (k in 0 until nT) {
                val u = k / nT.toFloat()
                val c = edge(u, 0f)
                val side = ((u * 4f).toInt())
                val (nx, ny) = when (side) { 0 -> 0f to -1f; 1 -> 1f to 0f; 2 -> 0f to 1f; else -> -1f to 0f }
                val tx = -ny; val ty = nx
                val path = androidx.compose.ui.graphics.Path().apply {
                    moveTo(c.x + tx * s * 0.3f, c.y + ty * s * 0.3f); lineTo(c.x + nx * s * 0.55f, c.y + ny * s * 0.55f); lineTo(c.x - tx * s * 0.3f, c.y - ty * s * 0.3f); close()
                }
                drawPath(path, Color(0xFF3A0606))
            }
            base { band(Color(0xFFD8302A), Color(0xFF8A1010), Color(0xFF2A0404)) }
            // yanlardan süzülen kan damlaları
            for (k in 0 until 6) {
                val left = k % 2 == 0
                val ph = fract(t * 0.32f + k * 0.37f)
                val x = if (left) s * 0.5f else w - s * 0.5f
                val y = s * 1.2f + ph * (w - s * 2.4f)
                val r = s * 0.22f * (1f - ph * 0.3f)
                val a = if (ph > 0.85f) (1f - ph) / 0.15f else 1f
                val drop = androidx.compose.ui.graphics.Path().apply {
                    moveTo(x, y - r * 3.2f); quadraticTo(x + r * 1.2f, y, x, y + r); quadraticTo(x - r * 1.2f, y, x, y - r * 3.2f); close()
                }
                drawPath(drop, Color(0xFF8A0000).copy(alpha = a))
                drawCircle(Color(0xFFFF6A5A).copy(alpha = a * 0.8f), r * 0.3f, Offset(x - r * 0.3f, y - r * 0.2f))
            }
            // üst bandın iç kenarından sarkan kan
            for (k in 0 until 5) {
                val x = w * (0.22f + k * 0.14f)
                val len = s * (0.35f + 0.45f * (0.5f + 0.5f * sin(t * 1.3f + k * 1.9f)))
                drawLine(Color(0xFF7A0000), Offset(x, s), Offset(x, s + len), s * 0.22f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            }
            // kanlı ay ve yarasalar
            val mc = Offset(w / 2, s * 0.45f)
            glow(mc, s * (2.6f + 0.6f * pulse), Color(0xFFFF2A1A), 0.55f + 0.3f * pulse)
            // ay: koyu kenarlı kızıl disk, sağda hilal gölgesi, kraterler ve ince parlak kenar
            val mr = s * 0.85f
            if (art == null) {
                drawCircle(dark, mr * 1.15f, mc)
                drawCircle(Brush.radialGradient(listOf(Color(0xFFFF9A7A), Color(0xFFD02A18), Color(0xFF7A0A06)), Offset(mc.x - mr * 0.35f, mc.y - mr * 0.35f), mr * 1.4f), mr, mc)
                drawCircle(Color(0x80300000), mr * 0.85f, Offset(mc.x + mr * 0.45f, mc.y + mr * 0.1f))
                for ((dx, dy, rr) in listOf(Triple(-0.3f, -0.2f, 0.18f), Triple(0.1f, 0.35f, 0.13f), Triple(-0.45f, 0.3f, 0.1f)))
                    drawCircle(Color(0x70500000), mr * rr, Offset(mc.x + mr * dx, mc.y + mr * dy))
                drawCircle(Color(0xFFFFB098).copy(alpha = 0.5f + 0.3f * pulse), mr, mc, style = Stroke(s * 0.08f))
            }
            for (k in 0..1) {
                val bx = mc.x + (if (k == 0) -1f else 1f) * s * (2.1f + 0.3f * sin(t * 1.5f + k)); val by = mc.y - s * 0.1f + sin(t * 2f + k * 2f) * s * 0.25f
                val flap = sin(t * 14f + k * 1.3f) * s * 0.35f
                val bat = androidx.compose.ui.graphics.Path().apply {
                    moveTo(bx, by); lineTo(bx - s * 0.55f, by - s * 0.2f - flap); lineTo(bx - s * 0.3f, by + s * 0.05f)
                    lineTo(bx, by + s * 0.15f); lineTo(bx + s * 0.3f, by + s * 0.05f); lineTo(bx + s * 0.55f, by - s * 0.2f - flap); close()
                }
                drawPath(bat, Color(0xFF140404))
            }
        }
        else -> {
            base { band(Color(0xFF8A8A90), Color(0xFF4A4A50), Color(0xFF1E1E22)) }
            deco { corners.forEach { rivet(it, s * 0.26f, Color(0xFF7A7A82)) } }
        }
    }
}

// =========================================================================== etiketler
/** Etiket rozeti: sıralama rozetleri. */
@Composable
fun TagChip(tag: JSONObject) {
    val id = tag.optString("id")
    val t = rememberTime()
    val (bg, fg) = when {
        id == "lvl1" -> Color(0xFF3A2A06) to Color(0xFFFFE27A)
        id == "lvl2" -> Color(0xFF2A2E34) to Color(0xFFE6EEF6)
        id == "lvl3" -> Color(0xFF3A2414) to Color(0xFFE8A060)
        id.startsWith("kill") -> Color(0xFF3A0E0E) to Color(0xFFFF6A5A)
        else -> Color(0xFF14243A) to Color(0xFF8CC8FF)
    }
    Box(Modifier.clip(RoundedCornerShape(3.dp)).background(bg).border(1.dp, fg.copy(alpha = 0.6f), RoundedCornerShape(3.dp)).padding(horizontal = 6.dp, vertical = 2.dp)) {
        PT(tag.optString("name"), 11.sp, fg)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagRow(tags: JSONArray?, modifier: Modifier = Modifier) {
    if (tags == null || tags.length() == 0) return
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (i in 0 until tags.length()) TagChip(tags.getJSONObject(i))
    }
}

// =========================================================================== lobi: sol üst kimlik kartı
@Composable
fun ProfileBadge(p: JSONObject, guest: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(modifier.pxPanel(Color(0xE01E1D19)).clickable { onClick() }.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
        ProfileAvatar(p.optInt("avatar"), p.optString("frame"), 58.dp, photo = p.optString("photo"), account = if (guest) -1 else p.optLong("id", -1))
        Spacer(Modifier.width(8.dp))
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PT(p.optString("name").ifEmpty { "Misafir" }, 17.sp, Px.Name)
            }
            if (!Mode.online) PT(if (guest) "Adını Seç" else "Sv ${p.optInt("level", 1)}", 12.sp, if (guest) Px.Clan else Px.Sub)
            else if (guest) PT("Hesap Aç · İlerlemen Kaybolmasın", 11.sp, Px.Clan)
            else PT("ID: ${fmtId(p.optLong("id"))}  ·  Sv ${p.optInt("level", 1)}", 12.sp, Px.Sub)
            val tags = p.optJSONArray("tags")
            if (tags != null && tags.length() > 0) {
                Spacer(Modifier.height(3.dp))
                val first = (0 until tags.length()).map { tags.getJSONObject(it) }.firstOrNull { true }
                if (first != null) TagChip(first)
            }
        }
    }
}

// =========================================================================== profil düzenleyici
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileEditor(close: () -> Unit, rename: () -> Unit) {
    val ctx = LocalContext.current
    val p = Account.profile.value
    var busy by remember { mutableStateOf(false) }
    val pick = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        Thread {
            val b64 = PhotoCache.encode(ctx, uri)
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                if (b64 == null) { busy = false; Toaster.show("Fotoğraf Okunamadı", false) }
                else Account.setPhoto(b64) { e -> busy = false; if (e != null) Toaster.show(e, false) else Toaster.show("Profil Fotoğrafı Yüklendi") }
            }
        }.start()
    }
    var notice by remember { mutableStateOf(false) }
    if (notice) PhotoNoticeDialog({ notice = false }) {
        if (!busy) pick.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
    ProfileEditorView(p, close, rename,
        // önce hak sahipliği ve herkese açıklık bildirimi
        pickPhoto = { if (!busy) notice = true },
        clearPhoto = { Account.setPhoto("") { e -> if (e != null) Toaster.show(e, false) else Toaster.show("Profil Fotoğrafı Kaldırıldı") } },
        setTitle = { k -> Account.setTitle(k) { e -> if (e != null) Toaster.show(e, false) else Toaster.show(if (k.isEmpty()) "Unvan Kaldırıldı" else "Unvan Seçildi") } },
    ) { avatar, frame ->
        Account.setProfile(avatar, frame) { e -> if (e != null) Toaster.show(e, false) else { Toaster.show("Profil Kaydedildi"); close() } }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProfileEditorView(
    p: JSONObject, close: () -> Unit, rename: () -> Unit,
    pickPhoto: () -> Unit = {}, clearPhoto: () -> Unit = {}, setTitle: (String) -> Unit = {},
    save: (Int, String) -> Unit,
) {
    var avatar by remember { mutableIntStateOf(p.optInt("avatar")) }
    var frame by remember { mutableStateOf(p.optString("frame")) }
    val savedPhoto = p.optString("photo").takeIf { it != "null" } ?: ""
    // V21: fotoğraf varken karakter resmi seçilirse önizleme hemen o resme geçer (eskiden fotoğraf üstte kalıyor, seçim değişmiyor gibiydi)
    var usePhoto by remember { mutableStateOf(savedPhoto.isNotEmpty()) }
    val photo = if (usePhoto) savedPhoto else ""
    val title = p.optJSONObject("title")
    PxDialog("Profil", close, width = 760.dp) {
        Row(Modifier.fillMaxWidth().height(250.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // önizleme
            Column(Modifier.width(220.dp).fillMaxHeight().pxPanel(Px.PanelDark).padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                ProfileAvatar(avatar, frame, 96.dp, photo = photo)
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PT(p.optString("name"), 18.sp, Px.Name, raw = true)
                    Spacer(Modifier.width(4.dp))
                    PxIcon("craft", size = 26.dp) { rename() }
                }
                PT("ID: ${fmtId(p.optLong("id"))}", 12.sp, Px.Sub)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PT("Sv ${p.optInt("level", 1)}", 14.sp, Px.Level)
                    PT("${fmt(p.optInt("kills"))} Öldürme", 14.sp, Color(0xFFFF8A7A))
                }
                p.optJSONObject("clan")?.let { c -> PT("${c.optString("name")} · ${c.optString("rank_name")}", 12.sp, Px.Clan) }
                if (title != null) { Spacer(Modifier.height(4.dp)); TitleChip(title, 11f) }
                PT("${fmt(p.optInt("hours"))} Saat Oynadın", 12.sp, Px.Sub)
                Spacer(Modifier.height(6.dp))
                TagRow(p.optJSONArray("tags"))
            }
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                PT("Cihazdan Fotoğraf", 15.sp, Px.Clan)
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PxButton(if (savedPhoto.isEmpty()) "Fotoğraf Seç" else "Değiştir", icon = "profile", color = Px.Blue, height = 38.dp, size = 13.sp) { pickPhoto() }
                    if (savedPhoto.isNotEmpty()) PxButton("Kaldır", icon = "trash", color = Px.Red, height = 38.dp, size = 13.sp) { clearPhoto() }
                }
                PT("Uygunsuz Fotoğraflar Yöneticiler Tarafından Kaldırılır.", 10.sp, Px.Sub)
                Spacer(Modifier.height(10.dp))
                PT("Unvan", 15.sp, Px.Clan)
                Spacer(Modifier.height(4.dp))
                val titles = p.optJSONArray("titles") ?: JSONArray()
                if (titles.length() == 0) PT("Sıralamada İlk 10'a Ya Da Bir Etkinlikte İlk 3'e Girince Unvan Kazanırsın. Etkinlik Unvanları 30 Gün Geçerlidir.", 12.sp, Px.Sub, maxLines = 2)
                else FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.clip(RoundedCornerShape(3.dp)).background(if (title == null) Color(0x553A6AB0) else Color(0x33000000))
                        .clickable { setTitle("") }.padding(horizontal = 8.dp, vertical = 5.dp)) { PT("Unvansız", 12.sp, Px.Sub) }
                    for (i in 0 until titles.length()) {
                        val t = titles.getJSONObject(i)
                        val on = title?.optString("kind") == t.optString("kind")
                        Box(Modifier.clip(RoundedCornerShape(3.dp)).background(if (on) Color(0x553A6AB0) else Color(0x33000000))
                            .border(if (on) 2.dp else 0.dp, if (on) Color.White else Color.Transparent, RoundedCornerShape(3.dp))
                            .clickable { setTitle(t.optString("kind")) }.padding(4.dp)) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                TitleChip(t, 11f)
                                // etkinlik unvanı: kalan gün
                                if (t.has("until")) PT("${((t.optLong("until") - System.currentTimeMillis()) / 86_400_000L).coerceAtLeast(0) + 1} Gün", 9.sp, Px.Sub)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                PT(if (photo.isEmpty()) "Karakter Resmi" else "Karakter Resmi (Seçersen Fotoğraf Yerine Geçer)", 15.sp, Px.Clan)
                Spacer(Modifier.height(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AVATARS.forEachIndexed { i, a ->
                        if (!a.pick) return@forEachIndexed
                        Box(Modifier.border(2.dp, if (i == avatar) Color.White else Color.Transparent).clickable { avatar = i; usePhoto = false }) {
                            ProfileAvatar(i, "", 56.dp)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                PT("Çerçeve", 15.sp, Px.Clan)
                Spacer(Modifier.height(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val season = remember { GameSession.ui("pass").optInt("season_id") }
                    for (f in visibleFrames(p, season)) {
                        val ok = frameUnlocked(f.id, p)
                        Column(Modifier.width(92.dp).clip(RoundedCornerShape(3.dp)).background(if (f.id == frame) Color(0x553A6AB0) else Color(0x33000000))
                            .clickable { if (ok) frame = f.id else Toaster.show("${f.name}: ${f.need}", false) }.padding(5.dp),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(contentAlignment = Alignment.Center) {
                                ProfileAvatar(avatar, f.id, 54.dp, photo = photo)
                                if (!ok) Box(Modifier.size(54.dp).background(Color(0xA0000000)), contentAlignment = Alignment.Center) { Icon("lock", 20.dp, Px.Sub) }
                            }
                            PT(f.name, 11.sp, if (ok) Px.Text else Px.Sub)
                            PT(f.need, 9.sp, Px.Sub, maxLines = 2)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            PxButton("Vazgeç", color = Px.Dark, height = 42.dp, size = 15.sp) { close() }
            Spacer(Modifier.width(8.dp))
            PxButton("Kaydet", height = 42.dp, size = 15.sp) {
                // karakter resmi seçildiyse kayıtlı fotoğraf kaldırılır (profilde karakter resmi görünür)
                if (savedPhoto.isNotEmpty() && !usePhoto) clearPhoto()
                save(avatar, frame)
            }
        }
    }
}

/**
 * Gelişim ekranı: "Skill Ağacı" (düğümler elmasla açılır, bağlı düğümden ilerlenir) ve "Savaşçı" (karakter seviyesi 1–10).
 */
@Composable
fun TreeScreen(close: () -> Unit) {
    var tick by remember { mutableIntStateOf(0) }
    val data = remember(tick) { GameSession.ui("tree") }
    Box(Modifier.fillMaxSize().background(Color(0xF2141310))) {
        Column(Modifier.fillMaxSize().padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PxIcon("close", size = 40.dp) { close() }
                Spacer(Modifier.width(10.dp))
                PT("Yetenek Ağacı", 24.sp, Px.Clan, outline = true)
                Spacer(Modifier.weight(1f))
                run {
                    Icon("gem", 22.dp, Color(0xFF7FE0FF))
                    Spacer(Modifier.width(4.dp))
                    PT(fmt(data.optInt("gems")), 20.sp, Color(0xFF7FE0FF))
                    if (data.optInt("credit") > 0) { Spacer(Modifier.width(8.dp)); PT("+ ${fmt(data.optInt("credit"))} Kredi", 14.sp, Px.Clan) }
                    Spacer(Modifier.width(10.dp))
                    var confirm by remember { mutableStateOf(false) }
                    PxButton(if (confirm) "Emin Misin? Elmaslar Kredi Olur" else "Sıfırla (${fmt(data.optInt("reset_cost"))} Altın)", color = Px.Red, size = 13.sp, height = 36.dp) {
                        if (!confirm) { confirm = true; return@PxButton }
                        confirm = false
                        val r = GameSession.cmd("tree_reset"); Toaster.show(r.msg, r.ok); tick++
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            TreeView(data) { tick++ }
        }
    }
}

@Composable
internal fun TreeView(data: JSONObject, changed: () -> Unit) {
    val nodes = remember(data) { data.optJSONArray("nodes").objs() }
    val byId = remember(nodes) { nodes.associateBy { it.optInt("id") } }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val skillArt = remember(nodes) { nodes.mapNotNull { it.optString("s").takeIf { s -> s.isNotEmpty() } }.distinct()
        .mapNotNull { s -> UiArt.image(ctx, "skill_" + s.lowercase())?.let { s to it } }.toMap() }
    var zoom by remember { mutableFloatStateOf(0.85f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var sel by remember { mutableIntStateOf(-1) }
    // açılış patlaması: (düğüm, başlangıç zamanı)
    var burst by remember { mutableStateOf(-1 to 0f) }
    val haptic = LocalHapticFeedback.current
    // yıldız tozu: (x, y, parlaklık) üçlüleri, birim cinsinden
    val stars = remember { val r = java.util.Random(31); FloatArray(150 * 3) { i -> if (i % 3 == 2) r.nextFloat() else (r.nextFloat() - 0.5f) * 34f } }
    val time by produceState(0f) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { value = (it - start) / 1e9f }
    }
    Row(Modifier.fillMaxSize()) {
        Box(
            Modifier.weight(1f).fillMaxHeight().clip(androidx.compose.foundation.shape.RoundedCornerShape(4.dp)).background(Color(0xFF0E0D0B))
                .pointerInput(Unit) {
                    detectTransformGestures { _, p, z, _ -> zoom = (zoom * z).coerceIn(0.35f, 2.5f); pan += p }
                },
        ) {
            Canvas(
                Modifier.fillMaxSize().pointerInput(nodes) {
                    detectTapGestures { o ->
                        val unit = 46.dp.toPx() * zoom
                        val c = Offset(size.width / 2f, size.height / 2f) + pan
                        val hit = nodes.minByOrNull { n ->
                            hypot(c.x + n.optDouble("x").toFloat() * unit - o.x, c.y + n.optDouble("y").toFloat() * unit - o.y)
                        }
                        if (hit != null && hypot(c.x + hit.optDouble("x").toFloat() * unit - o.x, c.y + hit.optDouble("y").toFloat() * unit - o.y) < 26.dp.toPx() * zoom.coerceAtLeast(0.7f))
                            sel = hit.optInt("id")
                    }
                },
            ) {
                val unit = 46.dp.toPx() * zoom
                val c = Offset(size.width / 2f, size.height / 2f) + pan
                fun pos(n: JSONObject) = Offset(c.x + n.optDouble("x").toFloat() * unit, c.y + n.optDouble("y").toFloat() * unit)
                // arka plan: merkez ışığı + 5/10/15 derinlik halkaları (anahtar düğüm kademeleri)
                drawCircle(Brush.radialGradient(listOf(Color(0x332A2418), Color.Transparent), c, unit * 17f), unit * 17f, c)
                // dal bulutsuları: her dal kendi renginde uzaktan parlar (yukarı hasar, sağ silah, aşağı can, sol çeviklik)
                for ((bx, by, fc) in listOf(Triple(0f, -9f, SkillGlyphs.Damage), Triple(9f, 0f, SkillGlyphs.Weapon), Triple(0f, 9f, SkillGlyphs.Life), Triple(-9f, 0f, SkillGlyphs.Agility))) {
                    val bc = Offset(c.x + bx * unit, c.y + by * unit)
                    drawCircle(Brush.radialGradient(listOf(fc.copy(alpha = 0.16f), Color.Transparent), bc, unit * 9f), unit * 9f, bc)
                }
                // yıldız tozu: sabit dağılım, yavaş titrer (kaydırınca hafif paralaks)
                for (sIdx in stars.indices step 3) {
                    val sx = c.x * 0.85f + stars[sIdx] * unit * 1.15f; val sy = c.y * 0.85f + stars[sIdx + 1] * unit * 1.15f
                    val tw = 0.35f + 0.65f * (0.5f + 0.5f * sin(time * (0.8f + stars[sIdx + 2] * 1.4f) + sIdx))
                    drawCircle(Color.White.copy(alpha = 0.10f + 0.28f * tw * stars[sIdx + 2]), (0.5f + 1.1f * stars[sIdx + 2]).dp.toPx(), Offset(sx, sy))
                }
                for (d in listOf(5f, 10f, 15f)) drawCircle(Color(0x14F6E05A), unit * d, c, style = Stroke(1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 8.dp.toPx()), time * 12f)))
                // bağlantılar
                for (n in nodes) {
                    val a = pos(n)
                    val links = n.optJSONArray("links") ?: continue
                    for (i in 0 until links.length()) {
                        val o = byId[links.getInt(i)] ?: continue
                        if (o.optInt("id") < n.optInt("id")) continue
                        val b = pos(o)
                        val oa = n.optBoolean("own"); val ob = o.optBoolean("own")
                        when {
                            oa && ob -> {
                                // enerji ışını: geniş yumuşak hale, altın gövde, beyaz öz; üstünde akan parlak zerreler
                                val zk = zoom.coerceIn(0.6f, 1.2f)
                                drawLine(Color(0x26F6E05A), a, b, 16.dp.toPx() * zk, StrokeCap.Round)
                                drawLine(Color(0x70F6C42A), a, b, 7.dp.toPx() * zk, StrokeCap.Round)
                                drawLine(Color(0xFFFFF2B0), a, b, 2.6.dp.toPx(), StrokeCap.Round)
                                val ph = ((n.optInt("id") * 37 + o.optInt("id") * 11) % 100) / 100f
                                for (k in 0..2) {
                                    val f = (time * 0.55f + ph + k / 3f) % 1f
                                    val q = Offset(a.x + (b.x - a.x) * f, a.y + (b.y - a.y) * f)
                                    drawCircle(Color(0x55FFF6C0), 6.dp.toPx() * zk, q)
                                    drawCircle(Color.White, 2.4.dp.toPx(), q)
                                }
                            }
                            oa || ob -> {
                                val fc = SkillGlyphs.family((if (oa) o else n).optString("s"))
                                drawLine(fc.copy(alpha = 0.85f), a, b, 2.5.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx()), -time * 20f))
                            }
                            else -> drawLine(Color(0xFF34322B), a, b, 2.dp.toPx())
                        }
                    }
                }
                // düğümler
                val pulse = 0.5f + 0.5f * sin(time * 4.5f)
                for (n in nodes) {
                    val p = pos(n)
                    val k = n.optInt("k")
                    val zs = zoom.coerceIn(0.6f, 1.5f)
                    val r = (if (k == 2) 23.dp else if (k == 1) 18.dp else 14.dp).toPx() * zs
                    val stat = if (n.optInt("id") == 0) "core" else n.optString("s")
                    val fam = SkillGlyphs.family(stat)
                    val own = n.optBoolean("own"); val av = n.optBoolean("av")
                    with(SkillGlyphs) { treeNode(p, r, k, own, av, fam, pulse, time) }
                    // simge: koyu gölge + renkli çizim (açıkken beyaza yakın parlak, alınabilirken aile renginde, kilitliyken soluk)
                    val gc = when { own -> Color(0xFFFFFFFF); av -> fam.copy(alpha = 0.95f); else -> Color(0xFF6A675C) }
                    // V20: Interface/skill_<istatistik>.png varsa o görsel (kilitliyken soluk), yoksa kodla çizilen simge
                    val art = skillArt[stat]
                    if (art != null) {
                        val d = (r * 1.25f).toInt()
                        drawImage(art, IntOffset.Zero, IntSize(art.width, art.height), IntOffset((p.x - d / 2f).toInt(), (p.y - d / 2f).toInt()), IntSize(d, d),
                            alpha = if (own) 1f else if (av) 0.85f else 0.35f, filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium)
                    } else with(SkillGlyphs) {
                        if (own || av) glyph(stat, Offset(p.x + r * 0.03f, p.y + r * 0.05f), r * 0.6f, Color(0xAA000000))
                        glyph(stat, p, r * 0.6f, gc)
                    }
                    if (n.optInt("id") == sel) drawCircle(Color.White, r + 6.dp.toPx(), p, style = Stroke(2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()), time * 30f)))
                }
                // açılış patlaması: genişleyen halka + saçılan kıvılcımlar
                val (bid, bt) = burst
                val bn = byId[bid]
                if (bn != null && time - bt < 0.7f) {
                    val e = (time - bt) / 0.7f
                    val p = pos(bn); val fam = SkillGlyphs.family(bn.optString("s"))
                    drawCircle(Color.White.copy(alpha = 1f - e), 18.dp.toPx() * (1f + 2f * e), p, style = Stroke(3.dp.toPx() * (1f - e) + 1f))
                    for (i in 0 until 16) {
                        val ang = i * 6.2832f / 16 + bid
                        val d = 60.dp.toPx() * e
                        drawCircle(fam.copy(alpha = 1f - e), 3.dp.toPx() * (1f - e * 0.5f), Offset(p.x + cos(ang) * d, p.y + sin(ang) * d + 30.dp.toPx() * e * e))
                    }
                }
            }
            // dal adları
            Column(Modifier.align(Alignment.BottomStart).padding(8.dp)) {
                val br = data.optJSONArray("branches")
                val fams = listOf(SkillGlyphs.Damage, SkillGlyphs.Weapon, SkillGlyphs.Life, SkillGlyphs.Agility)
                for (i in 0 until (br?.length() ?: 0)) Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(fams[i]))
                    Spacer(Modifier.width(6.dp))
                    PT(com.zenvex.online.game.I18n.t(br!!.getString(i)) + listOf(" ↑", " →", " ↓", " ←")[i], 12.sp)
                }
            }
            PT("İki parmakla yakınlaştır / kaydır", 11.sp, Px.Sub, Modifier.align(Alignment.TopCenter).padding(6.dp))
        }
        Spacer(Modifier.width(8.dp))
        // seçili düğüm
        PxPanel(Modifier.width(230.dp).fillMaxHeight(), pad = 10.dp) {
            val n = byId[sel]
            if (n == null) {
                PT("Bir düğüme dokun", 16.sp, Px.Sub)
                Spacer(Modifier.height(8.dp))
                PT("Düğümler elmasla açılır. Ortadan başla, açık bir düğüme bağlı olanları alabilirsin. Her seviye ayrıca +5 Can ve +1 Yumruk Hasarı verir. Sıfırlayınca harcadığın elmas kredi olarak kalır.",
                    13.sp, Px.Text, maxLines = 8)
                Spacer(Modifier.height(10.dp))
                for (st in listOf("FistPct" to "Hasar", "Crit" to "Kritik", "BladePct" to "Silah", "HpFlat" to "Can", "DmgTaken" to "Savunma", "Dodge" to "Çeviklik"))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
                        Canvas(Modifier.size(22.dp)) { with(SkillGlyphs) { glyph(st.first, center, size.minDimension * 0.42f, family(st.first)) } }
                        Spacer(Modifier.width(8.dp)); PT(st.second, 13.sp, SkillGlyphs.family(st.first))
                    }
            } else {
                val k = n.optInt("k")
                val stat = if (n.optInt("id") == 0) "core" else n.optString("s")
                val fam = SkillGlyphs.family(stat)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Canvas(Modifier.size(64.dp)) {
                        val r = size.minDimension * 0.32f
                        val own = n.optBoolean("own"); val av = n.optBoolean("av")
                        with(SkillGlyphs) {
                            treeNode(center, r, k, own, av, fam, 0.5f, time)
                            glyph(stat, Offset(center.x + r * 0.03f, center.y + r * 0.05f), r * 0.6f, Color(0xAA000000))
                            glyph(stat, center, r * 0.6f, if (own) Color.White else fam)
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Column {
                        PT(listOf("Küçük", "Belirgin", "ANAHTAR")[k.coerceIn(0, 2)], 12.sp, if (k == 2) Px.Clan else Px.Sub)
                        PT(SkillGlyphs.familyName(stat), 12.sp, fam)
                    }
                }
                Spacer(Modifier.height(4.dp))
                PT(n.optString("name"), 18.sp, maxLines = 3)
                Spacer(Modifier.height(4.dp))
                PT(n.optString("desc"), 14.sp, Px.Name, maxLines = 4)
                Spacer(Modifier.weight(1f))
                when {
                    n.optBoolean("own") -> PT("✔ Açık", 16.sp, Px.Name)
                    n.optBoolean("av") && data.optInt("level") < n.optInt("req") -> PT("Seviye ${n.optInt("req")} Gerekli", 14.sp, Px.Orange)
                    n.optBoolean("av") -> PxButton("Aç · ${fmt(n.optInt("cost"))} Elmas", Modifier.fillMaxWidth(), Px.Green, icon = "gem", size = 16.sp,
                        enabled = data.optInt("gems") + data.optInt("credit") >= n.optInt("cost")) {
                        val r = GameSession.cmd("tree_unlock", "id" to n.optInt("id")); Toaster.show(r.msg, r.ok)
                        if (r.ok) { burst = n.optInt("id") to time; haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
                        changed()
                    }
                    else -> PT("Önce bağlı bir düğümü aç", 13.sp, Px.Sub, maxLines = 2)
                }
            }
        }
    }
}
