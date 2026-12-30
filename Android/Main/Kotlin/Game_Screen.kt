package com.zenvex.online.ui

import com.zenvex.online.game.quiet
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.zenvex.online.game.Account
import com.zenvex.online.game.Atlas
import com.zenvex.online.game.Audio
import com.zenvex.online.game.GameSession
import com.zenvex.online.game.GameUi
import com.zenvex.online.game.GameView
import com.zenvex.online.game.HudLayout
import com.zenvex.online.game.I18n
import com.zenvex.online.game.Mode
import com.zenvex.online.game.Figures
import com.zenvex.online.game.Native
import com.zenvex.online.game.Online
import com.zenvex.online.game.Settings
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer

/** Arkasında oyunun her zaman görüneceği katmanlar (yan menü, NPC konuşması, sohbet, ölüm ekranı) */
private val SEE_THROUGH = setOf(Overlay.None, Overlay.Name, Overlay.Layout, Overlay.Menu, Overlay.Npc, Overlay.Chat, Overlay.Dead, Overlay.Player, Overlay.Deep)

/** Birbirine yakın pencereler tek yerde durur: birinden ötekine soldaki raftan, oyuna dönmeden geçilir */
private val SHELVES = listOf(
    listOf(Overlay.Bag, Overlay.Craft, Overlay.Skills, Overlay.Chars),
    listOf(Overlay.Quests, Overlay.Pass, Overlay.Event, Overlay.Mail),
    listOf(Overlay.Camp, Overlay.Fishing),
)

@Composable
private fun Shelf(all: List<Overlay>, now: Overlay, go: (Overlay) -> Unit) {
    Column(Modifier.width(66.dp).fillMaxHeight().background(Color(0xFF14130F)).padding(start = 8.dp, top = 8.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (o in all) {
            val (name, icon) = when (o) {
                Overlay.Bag -> "Çanta" to "bag"; Overlay.Craft -> "Üretim" to "craft"; Overlay.Skills -> "Yetenekler" to "magic"; Overlay.Chars -> "Kahraman" to "profile"
                Overlay.Quests -> "Görevler" to "quest"; Overlay.Pass -> "Sezon" to "crown"; Overlay.Event -> "Etkinlik" to "calendar"; Overlay.Mail -> "Posta" to "mail"
                Overlay.Camp -> "Kamp" to "flame"; else -> "Balık" to "pin"
            }
            val on = o == now
            Column(Modifier.fillMaxWidth().weight(1f, fill = false).height(64.dp).pxPanel(if (on) Px.Dark else Px.PanelDark)
                .then(if (on) Modifier.border(2.dp, Px.Clan, RoundedCornerShape(3.dp)) else Modifier)
                .semantics { role = Role.Tab }.clickable { if (!on) { Audio.play("click", bus = Audio.Bus.Ui); go(o) } },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(icon, 26.dp, if (on) Px.Clan else Px.Text)
                PT(name, 11.sp, if (on) Px.Text else Px.Sub, fit = true)
            }
        }
    }
}

/** Oyunu tamamen örten (opak, tam ekran) pencereler */
private val FULL_OVERLAYS = setOf(
    Overlay.Settings, Overlay.Bag, Overlay.Craft, Overlay.CraftBench, Overlay.Merchant, Overlay.Map, Overlay.Quests, Overlay.Pass,
    Overlay.Event, Overlay.Skills, Overlay.Me, Overlay.Mail, Overlay.Clan, Overlay.Top, Overlay.Cheat, Overlay.Garage,
    Overlay.PlayerProfile, Overlay.WizardMap, Overlay.Shop, Overlay.Chars, Overlay.Fishing, Overlay.Camp,
)

internal enum class Overlay {
    None, Menu, Settings, Bag, Craft, Merchant, Chat, Map, Dead, Trade,
    Quests, Pass, Event, Skills, Me, Mail, Clan, Top, Cheat, Dog, Npc, Garage, Player, PlayerProfile, WizardMap, CraftBench, Shop, Chars, Fishing, Camp, Deep, Layout, Name,
}

/**
 * Oyun ekranı: GameView (dünya + dövüş tuşları) ve üstünde Zombix düzeninde piksel arayüz.
 * Envanter, üretim, tüccar, görevler, sezon, yetenekler, posta ve klan buradan açılır.
 */
@Composable
fun GameScreen(world: LiveWorld, toLobby: () -> Unit) {
    val view = world.view ?: return
    var overlay by remember { mutableStateOf(Overlay.None) }
    var npcKind by remember { mutableIntStateOf(1) }
    // dokunulan oyuncu (Online uid, ad)
    var picked by remember { mutableStateOf("" to "") }
    remember {
        val v = view
        world.events.target = object : GameUi {
            override fun onDeath() { v.post { overlay = Overlay.Dead } }
            override fun onOpen(panel: String) {
                v.post {
                    // bir pencere açıkken oyun ekranındaki tuşlar (mini harita, etkileşim, NPC) başka pencere açmaz
                    if (overlay != Overlay.None) return@post
                    if (panel.startsWith("player:")) {
                        val (u, n) = panel.removePrefix("player:").split('|', limit = 2).let { it[0] to it.getOrElse(1) { "Oyuncu" } }
                        picked = u to n; overlay = Overlay.Player; return@post
                    }
                    if (panel.startsWith("npc:")) { npcKind = panel.substring(4).toIntOrNull() ?: 1; overlay = Overlay.Npc; return@post }
                    overlay = when (panel) {
                        "name" -> Overlay.Name
                        "bag" -> Overlay.Bag; "craft" -> Overlay.Craft; "craft_bench" -> Overlay.CraftBench; "merchant" -> Overlay.Merchant
                        "chat" -> Overlay.Chat; "map" -> Overlay.Map; "trade" -> Overlay.Trade
                        "quests" -> Overlay.Quests; "dog" -> Overlay.Dog; "fishing" -> Overlay.Fishing; "deep" -> Overlay.Deep; else -> Overlay.Menu
                    }
                }
            }
            override fun onToast(msg: String, warn: Boolean) { v.post { if (warn) Toaster.warn(msg) else Toaster.show(msg) } }
            override fun onLevelUp(level: Int) { v.post { Online.system("Seviye $level oldun!"); Account.claimLevelGems(); Account.refresh() } }
        }
        v.localName = Account.name.value.ifEmpty { GameSession.ui("profile").optString("name") }
        v.localClan = Account.clan.value?.name ?: ""
        v.serverTitle = GameSession.server.value.title
        v
    }
    // çevrimiçi dünya menüde de durmaz (yalnız bağlantı koparsa oturum dünyayı durdurur)
    // tek oyunculu: çanta, harita, menü gibi pencereler açıkken dünya durur (pencerede gezerken ısırılmazsın)
    view.paused = !Mode.online && (overlay in FULL_OVERLAYS || overlay == Overlay.Menu || overlay == Overlay.Layout || overlay == Overlay.Dog || overlay == Overlay.Deep)
    // tam ekran pencere oyunu tamamen örtüyorsa sahne çizilmez (dünya 20 Hz işlemeye devam eder): görünmeyen sahneyi
    // saniyede 60 kez çizmek boşa GPU/işlemci ve ısı demekti. Saydam arka plan ayarında oyun görünür, çizim sürer.
    view.covered = overlay in FULL_OVERLAYS && !com.zenvex.online.game.Settings.current.uiTransparent
    // oturum düştü (başka cihaz, bakım, yasak, bağlantı): lobiye dön, nedeni lobide gösterilir
    val kicked = com.zenvex.online.game.Session.kicked.value
    LaunchedEffect(kicked) { if (kicked != null) toLobby() }
    // güvenlik ağı: oturum oyundayken sessizce kapandıysa (atılma nedeni yoksa) donuk dünyada bekletme, lobiye dön
    val sessionState = com.zenvex.online.game.Session.state.value
    LaunchedEffect(sessionState) {
        if (sessionState == com.zenvex.online.game.Session.State.Off) {
            delay(800)
            if (com.zenvex.online.game.Session.state.value == com.zenvex.online.game.Session.State.Off) {
                Toaster.show("Oturum Kapandı, Tekrar Gir", false); toLobby()
            }
        }
    }
    // öğretici: harita, yetenek ağacı ve posta açılınca ilgili adım ilerler
    // pencere açıkken hikâye sahnesi bekler, kapanınca başlar
    LaunchedEffect(overlay == Overlay.None) { GameSession.cmdNoSave("scene", "do" to "busy", "on" to (overlay != Overlay.None)) }
    LaunchedEffect(overlay) {
        when (overlay) {
            Overlay.Map -> Tut.ping("map")
            Overlay.Skills -> Tut.ping("skills")
            Overlay.Mail -> Tut.ping("mail")
            else -> {}
        }
    }
    DisposableEffect(Unit) {
        Online.onChat = { l ->
            if (l.channel != "system") view.bubble(l.name, l.text)
            // oyunun kendi iletileri çevrilir, oyuncuların yazdıkları olduğu gibi kalır
            view.addChat(if (l.channel == "system") "${I18n.t(l.name)}: ${I18n.t(l.text)}"
                else (if (l.tag == "Fısıltı") "[${I18n.t("Fısıltı")}] " else "") + "${l.name}: ${l.text}") }
        onDispose {
            Online.onChat = null
            world.events.target = null
            view.paused = false; view.covered = false
            if (Online.trade.value != null) Online.cancelTrade()
            GameSession.save(cloud = true)
            Online.stop()
            // son kayıt gönderildikten sonra oturum kapanır
            val my = com.zenvex.online.game.Session.sid
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ com.zenvex.online.game.Session.endIf(my) }, 1500)
        }
    }
    BackHandler {
        overlay = when (overlay) { Overlay.None -> if (view.opening.intValue > 0) Overlay.None else Overlay.Menu; Overlay.Name -> Overlay.Name; Overlay.Dead, Overlay.Deep -> if (overlay == Overlay.Deep && GameSession.ui("deep").optJSONObject("run") == null) Overlay.None else overlay; Overlay.Settings -> Overlay.Menu; else -> Overlay.None }
    }
    val close = { overlay = Overlay.None }
    // yönetici işlemleri: 30 sn'de bir kuyruk okunur ve uygulanır (eşya silme, altın, atma, mesaj)
    LaunchedEffect(Unit) {
        while (Account.loggedIn && Mode.online) {
            Account.actionsPull { r ->
                r.onSuccess { list ->
                    val ids = ArrayList<Long>()
                    for (i in 0 until list.length()) {
                        val o = list.getJSONObject(i); val a = o.getJSONObject("a")
                        ids += o.optLong("id")
                        when (a.optString("t")) {
                            "kick" -> { Toaster.show(a.optString("msg").ifEmpty { "Yönetici seni oyundan çıkardı" }, false); GameSession.save(cloud = true); toLobby() }
                            "msg" -> { Online.system("Yönetici: " + a.optString("msg")); Toaster.show(a.optString("msg")) }
                            else -> { val res = GameSession.cmd("admin_action", "a" to a); if (res.msg.isNotEmpty()) Toaster.show(res.msg, false) }
                        }
                    }
                    if (ids.isNotEmpty()) { Account.actionsDone(ids); GameSession.save(cloud = true) }
                }
            }
            delay(30_000)
        }
    }
    // etkinlik puanı: 20 sn'de bir sayaç farkı sunucuya
    LaunchedEffect(Unit) { while (true) { delay(20_000); com.zenvex.online.game.Events.tick() } }
    // oyun içinde isim değişince: başımızın üstündeki ad, oyun kaydı ve diğer oyunculara yayın anında yenilenir
    val myName = Account.name.value
    LaunchedEffect(myName) {
        if (myName.isNotEmpty() && myName != view.localName) {
            view.localName = myName
            GameSession.cmd("set_name", "name" to myName)
            Online.rename(myName)
        }
    }
    // yeni oyuncu ilk kez girince Uyanış sahnesi oynar
    LaunchedEffect(Unit) { GameSession.cmdNoSave("scene", "do" to "enter") }
    // klan güçlendirmeleri oyuna uygulanır (hasar, tecrübe, hız)
    LaunchedEffect(Account.clan.value) {
        val b = Account.clan.value?.json?.optJSONObject("boosts")
        GameSession.cmd("clan_boost", "dmg" to (b?.optInt("dmg") ?: 0), "xp" to (b?.optInt("xp") ?: 0), "speed" to (b?.optInt("speed") ?: 0))
    }
    Box(Modifier.fillMaxSize()) {
        // açılış gecesi beklenirken bugünün göstergeleri bir an bile görünmez
        var begun by remember { mutableStateOf(!openingDue) }
        if (view.opening.intValue != 0) SideEffect { begun = true }
        if ((overlay == Overlay.None || overlay == Overlay.Layout) && !view.building.value && !view.cinematic.value && view.opening.intValue == 0 && begun) Hud { overlay = it }
        if (view.opening.intValue in 1..8 && !view.cinematic.value && overlay == Overlay.None) PT("Açılışı Geç", 13.sp, Color(0xB3FFFFFF),
            Modifier.align(Alignment.TopEnd).clickable { GameSession.cmdNoSave("opening", "do" to "skip") }.padding(horizontal = 22.dp, vertical = 16.dp))
        // tam ekran pencerelerin arkası düz (oyun görünmez); ayarlardan şeffaf yapılabilir
        // her pencerenin altında dokunuşu yutan katman: pencere dışına dokunmak alttaki oyun tuşlarına geçmez
        // (sohbet hariç: sohbet açıkken oyun oynanmaya devam eder, ama oyun tuşları pencere açmaz)
        if (overlay != Overlay.None && overlay != Overlay.Chat) {
            val solid = overlay !in SEE_THROUGH && !com.zenvex.online.game.Settings.current.uiTransparent
            Box(Modifier.fillMaxSize().then(if (solid) Modifier.background(Color(0xFF15140F)) else Modifier)
                .clickable(remember { MutableInteractionSource() }, null) {})
        }
        val shelf = SHELVES.firstOrNull { overlay in it }
        Row(Modifier.fillMaxSize()) {
        if (shelf != null) Shelf(shelf, overlay) { Motion.sibling(); overlay = it }
        Box(Modifier.weight(1f).fillMaxHeight()) { when (overlay) {
            Overlay.Menu -> SideMenu(close, { overlay = it }) { GameSession.save(cloud = true); toLobby() }
            Overlay.Settings -> SettingsScreen(back = { overlay = Overlay.Menu; view.post { view.requestLayout() } }, inGame = true)
            Overlay.Bag -> InventoryScreen(close, inGame = true, onBuild = { s -> overlay = Overlay.None; view.startBuild(s) }) { overlay = Overlay.Craft }
            Overlay.Craft -> CraftScreen(close)
            Overlay.CraftBench -> CraftScreen(close, bench = true)
            Overlay.Merchant -> MerchantScreen(close) { overlay = Overlay.Shop }
            Overlay.Quests -> QuestsScreen(close, inGame = true)
            Overlay.Pass -> PassScreen(close)
            Overlay.Event -> EventDialog(close)
            Overlay.Skills -> TreeScreen(close)
            Overlay.Dog -> DogDialog(close)
            Overlay.Npc -> NpcDialogScreen(npcKind, close) { o ->
                overlay = when (o) {
                    "merchant" -> Overlay.Merchant; "quests" -> Overlay.Quests; "dog" -> Overlay.Dog; "garage" -> Overlay.Garage
                    "wizard_map" -> Overlay.WizardMap; "fishing" -> Overlay.Fishing; "camp" -> Overlay.Camp; "deep" -> Overlay.Deep; else -> Overlay.None
                }
            }
            // imePadding: klavye açılınca sohbet paneli klavyenin üstüne kayar
            // sohbet: oyun arkada görünür ve oynanır (karartma yok); panel yarı saydam, ekranın yüksekliği boyunca
            Overlay.Chat -> Box(Modifier.fillMaxSize().imePadding().padding(start = 8.dp, top = 8.dp, bottom = 8.dp)) {
                ChatPanel(Modifier.width(520.dp).fillMaxHeight().align(Alignment.CenterStart), close,
                    onPlayer = { u, n -> picked = u to n; overlay = Overlay.Player })
            }
            Overlay.Map -> WorldMapScreen(close)
            Overlay.WizardMap -> WizardMapScreen(close)
            Overlay.Trade -> TradeScreen(close)
            Overlay.Mail -> MailScreen(close)
            Overlay.Clan -> ClanScreen({ overlay = Overlay.None; view.localClan = Account.clan.value?.name ?: ""; Online.setIdentity(view.localName, "") }, inGame = true)
            Overlay.Top -> TopDialog(close)
            Overlay.Garage -> GarageScreen(close)
            Overlay.Fishing -> FishingScreen(close)
            Overlay.Camp -> CampScreen(close)
            Overlay.Deep -> DeepScreen(close)
            Overlay.Me -> PlayerProfileDialog(Account.id.value.toString(), close)
            Overlay.Player -> PlayerMenu(picked.first, picked.second, close,
                trade = { Online.requestTrade(picked.first); overlay = Overlay.Trade },
                profile = { overlay = Overlay.PlayerProfile })
            Overlay.PlayerProfile -> PlayerProfileDialog(picked.second, close)
            Overlay.Cheat -> DevMenu(close)
            Overlay.Shop -> ShopScreen(close)
            Overlay.Chars -> CharactersScreen(close, watch = close)
            Overlay.Dead -> DeadDialog({ overlay = Overlay.None }, toLobby)
            Overlay.Layout -> LayoutEditor(close)
            Overlay.Name -> NamePrompt { close(); GameSession.cmd("opening", "do" to "name") }
            Overlay.None -> {}
        } }
        }
        // bağlantı koptu: dünya durdu, yeniden bağlanılıyor
        if (com.zenvex.online.game.Session.state.value == com.zenvex.online.game.Session.State.Lost) ConnectionLost()
        // gelen takas isteği
        Online.tradeRequest.value?.let { (_, n) ->
            Box(Modifier.align(Alignment.TopCenter).padding(top = 90.dp)) {
                PxPanel(Modifier.width(340.dp)) {
                    PT("$n seninle takas yapmak istiyor", 16.sp, maxLines = 2)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PxButton("Reddet", Modifier.weight(1f), Px.Red, height = 40.dp, size = 15.sp) { Online.declineTrade() }
                        PxButton("Kabul", Modifier.weight(1f), height = 40.dp, size = 15.sp) { Online.acceptTrade(); overlay = Overlay.Trade }
                    }
                }
            }
        }
    }
}

/** Bağlantı koptuğunda tüm ekranı kaplayan uyarı (oyun durur; 90 sn içinde dönmezse lobiye atılır). */
@Composable
private fun ConnectionLost() {
    val t = rememberTime()
    Box(Modifier.fillMaxSize().background(Color(0xB0000000)).clickable(remember { MutableInteractionSource() }, null) {}, contentAlignment = Alignment.Center) {
        Column(Modifier.metalFrame().padding(horizontal = 30.dp, vertical = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon("radio", 40.dp, Px.Orange.copy(alpha = 0.5f + 0.5f * kotlin.math.sin(t * 4f)))
            Spacer(Modifier.height(8.dp))
            PT("Bağlantı Koptu", 26.sp, Px.Orange, outline = true)
            PT("Yeniden Bağlanılıyor… Dünya Bağlantı Gelene Kadar Durdu.", 14.sp, Px.Text, maxLines = 2)
        }
    }
}

// =========================================================================== HUD
@Composable
internal fun BoxScope.Hud(open: (Overlay) -> Unit) {
    var inv by remember { mutableStateOf(JSONObject()) }
    var points by remember { mutableIntStateOf(0) }
    var prize by remember { mutableIntStateOf(0) }
    var gold by remember { mutableLongStateOf(0L) }
    var gems by remember { mutableLongStateOf(0L) }
    var story by remember { mutableStateOf(JSONArray()) }
    var level by remember { mutableIntStateOf(0) }
    // seviye atlayınca mağaza durumu yenilenir: seviye paketi teklifi (5/10/25) o an açılır
    LaunchedEffect(level) { if (level > 0) com.zenvex.online.game.Store.refresh() }
    LaunchedEffect(Unit) {
        // ham metin değişmediyse çözümlenmez ve durum yeniden atanmaz: HUD her 400 ms'de baştan oluşturulmaz
        var lastInv = ""; var lastProf = ""; var lastQuests = ""
        while (true) {
            val ri = GameSession.uiRaw("inventory")
            if (ri != lastInv) { lastInv = ri; inv = runCatching { JSONObject(ri) }.getOrDefault(JSONObject()) }
            val rp = GameSession.uiRaw("profile")
            if (rp != lastProf) {
                lastProf = rp
                val prof = runCatching { JSONObject(rp) }.getOrDefault(JSONObject())
                level = prof.optInt("level")
                points = prof.optInt("points")
                gold = prof.optLong("gold"); gems = prof.optLong("gems")
            }
            val rq = GameSession.uiRaw("quests")
            if (rq != lastQuests) { lastQuests = rq; story = runCatching { JSONObject(rq) }.getOrDefault(JSONObject()).optJSONArray("story") ?: JSONArray()
                prize = GameSession.ui("pass").optJSONArray("rewards").objs().count { it.optBoolean("reached") && !it.optBoolean("free_claimed") } }
            delay(400)
        }
    }
    // etkin rehber adımı: hangi tuşun parlayıp ok göstereceğini belirler
    val gstep = (0 until story.length()).map { story.getJSONObject(it) }
        .firstOrNull { it.optBoolean("guide") && it.optBoolean("on") && !it.optBoolean("ready") }?.optString("id").orEmpty()
    // sol üst portre (GameView çizer): dokununca kendi profilin (başkalarının gördüğü gibi) + düzenleme
    Box(Modifier.align(Alignment.TopStart).padding(start = 12.dp, top = 10.dp).size(68.dp)
        .clickable(remember { MutableInteractionSource() }, null) { open(Overlay.Me) })
    // etkinlik afişi: üst orta, bölge adının altında; 10. seviyeden önce yok, boss çubuğu ya da üs kartı varken gizli
    val evOn = level >= com.zenvex.online.game.Events.MIN_LEVEL && !com.zenvex.online.game.HudLayout.topBusy &&
        com.zenvex.online.game.Events.current.optBoolean("active")
    com.zenvex.online.game.HudLayout.eventShown = evOn
    if (evOn) EventBanner(Modifier.align(Alignment.TopCenter).padding(top = 50.dp)) { open(Overlay.Event) }
    // (görev takipçisi kaldırıldı: görevler Görevler tuşunda; ekranda yalnız haritadaki hedef işareti kalır)
    // sağ üst, haritanın solunda tek sıra: görevler, yetenekler, posta, menü; altında altın ve elmas
    Column(Modifier.align(Alignment.TopEnd).padding(end = 150.dp, top = 12.dp), horizontalAlignment = Alignment.End) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (Account.admin.value) PxIcon("dev", size = 44.dp, tint = Px.Orange, color = Color(0xCC3A2A1A)) { open(Overlay.Cheat) }
            if (Mode.online) ShopButton { open(Overlay.Shop) }
            // rozet: sezon biletinde alınmayı bekleyen ödül
            PxIcon("quest", size = 44.dp, badge = prize) { open(if (prize > 0) Overlay.Pass else Overlay.Quests) }
            Box {
                PxIcon("magic", size = 44.dp, badge = points) { open(Overlay.Skills) }
                if (gstep == "g6e") { TutPulse(Modifier.matchParentSize()); TutTap("Yetenekler", above = false) }
            }
            Box {
                PxIcon("mail", size = 44.dp, badge = Account.unread.intValue) { open(Overlay.Mail) }
                if (gstep == "g6f") { TutPulse(Modifier.matchParentSize()); TutTap("Posta", above = false) }
            }
            PxIcon("menu", size = 44.dp) { open(Overlay.Menu) }
        }
        Spacer(Modifier.height(6.dp))
        // altın ve elmas tek kompakt kapsülde (genişlik içeriğe göre; dokununca mağaza)
        CurrencyPill(gold, gems, if (Mode.online) ({ open(Overlay.Shop) }) else null)
        if (Mode.online) OfferStrip { open(Overlay.Shop) }
    }
    // alt orta: hızlı eşyalar + çanta + sohbet çubuğu
    Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.onGloballyPositioned { r -> val b = r.boundsInRoot(); com.zenvex.online.game.HudLayout.pocketRow = floatArrayOf(b.left, b.top, b.right, b.bottom) },
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            val slots = inv.optJSONArray("slots") ?: JSONArray()
            // cepler (çantada sol sütun): basınca kullanılır, bekleme süresi tuşun üstünde
            for (k in 0 until inv.optInt("pockets", 4)) {
                val o = slots.optJSONObject(k)
                Box {
                    PocketButton(o, k) {
                        if (o == null) {
                            // V20: boş cebe dokununca eldeki silah/alet cebe girer (el boşalır); cebe yeniden dokununca ele alınır
                            val held = inv.optJSONObject("eq")?.optJSONObject("weapon")?.optString("id").orEmpty()
                            if (held.isEmpty()) { open(Overlay.Bag); return@PocketButton }
                            val r = GameSession.cmd("pocket_stash", "slot" to k)
                            Toaster.show(r.msg, r.ok)
                            inv = GameSession.ui("inventory")
                            return@PocketButton
                        }
                        val r = GameSession.cmd("use", "slot" to k)
                        if (r.msg.isNotEmpty() && !r.msg.startsWith("Bekleme")) Toaster.show(r.msg, r.ok)
                        inv = GameSession.ui("inventory")
                    }
                    // öğretici: cepteki bandaj parlar ("Cepten Kullan" adımı)
                    if (gstep == "g5b" && o?.optString("id") == "bandage") {
                        TutPulse(Modifier.matchParentSize()); TutTap("Dokun: Kullan")
                    }
                }
            }
            Box(Modifier.onGloballyPositioned { r -> val b = r.boundsInRoot(); com.zenvex.online.game.HudLayout.bagBtn = floatArrayOf(b.left, b.top, b.right, b.bottom) }) {
                PxIcon("bag", size = 54.dp, color = Color(0xCC4A3A26)) { open(Overlay.Bag) }
                // öğretici: üretim, kuşanma, tezgâh ve cep adımlarında çantayı göster (bandaj cepteyse cep parlar)
                val bandInPocket = (0 until inv.optInt("pockets", 4)).any { inv.optJSONArray("slots")?.optJSONObject(it)?.optString("id") == "bandage" }
                // ana görevlerin el üretimi adımları da (ör. İlk Yardım Kiti) çantayı gösterir
                val craftHand = (0 until story.length()).map { story.getJSONObject(it) }
                    .any { it.optBoolean("on") && !it.optBoolean("ready") && it.has("craft") && !it.optBoolean("bench") }
                // kaya kırma adımı: kazma elde değilse çanta gösterilir
                val pickHeld = inv.optJSONObject("eq")?.optJSONObject("weapon")?.optString("id")?.startsWith("t_pick_") == true
                if ((gstep in BAG_STEPS || craftHand || (gstep == "g4e" && !pickHeld)) && !(gstep == "g5b" && bandInPocket)) {
                    TutPulse(Modifier.matchParentSize())
                    TutTap("Çantayı Aç")
                }
            }
            // yuvasında aracı olana çantanın sağında binme tuşu
            VehRideButton(50.dp)
        }
        // sohbet çubuğu yalnız çevrimiçi sürümde
        if (Mode.online) Spacer(Modifier.height(6.dp))
        if (Mode.online) Box {
        Row(
            Modifier.width(380.dp).height(38.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xB0201F1C))
                .clickable { open(Overlay.Chat) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.fillMaxHeight().background(Px.Green).padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                PT("Genel Sohbet", 15.sp)
            }
            PT("Mesaj", 15.sp, Px.Sub, Modifier.weight(1f).padding(start = 14.dp))
            Icon("chat", 34.dp, modifier = Modifier.padding(end = 4.dp))
        }
        if (gstep == "g7b") {
            Box(Modifier.matchParentSize()) { TutPulseWide() }
            TutTap("Sohbete Yaz")
        }
        }
    }
    // ilk giriş kontrol rehberi: her şeyin üstünde
    ControlsGuide()
    // öğretici balonu: kontrol rehberinin de üstünde (arkada kalıp okunmuyordu)
    GuideBubble()
}

/**
 * Düğme yerleşimi: oyun durur; yürüme joystiği, saldırı ve yuvarlanma tuşu yuvarlak işaretinden sürüklenir, seçilenin boyu
 * ayarlanır. Göstergenin kalanı (can, harita, menü, cepler) yerinden oynamaz. Sürüklerken gerçek tuş anında yerini değiştirir;
 * Kaydet'e basılmazsa eski hâline döner.
 */
@Composable
private fun LayoutEditor(close: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val root = androidx.compose.ui.platform.LocalView.current
    val dn = androidx.compose.ui.platform.LocalDensity.current
    val before = remember { Settings.current }
    var picked by remember { mutableStateOf("attack") }
    var kept by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { if (!kept) Settings.preview(before) } }
    val t = rememberTime()   // işaretler her karede gerçek tuşu izler
    val s = Settings.shown.value
    Box(Modifier.fillMaxSize().background(Color(0x66000000))) {
        for ((id, name) in LAYOUT_PARTS) androidx.compose.runtime.key(id) {
            HudLayout.parts[id]?.let { r ->
            val on = id == picked
            // işaret tuştan biraz geniştir; parmak kenarından da tutabilir
            val pad = with(dn) { 9.dp.toPx() }
            Box(Modifier.offset { androidx.compose.ui.unit.IntOffset((r[0] - pad).roundToInt(), (r[1] - pad).roundToInt()) }
                .size(with(dn) { (r[2] - r[0] + pad * 2).toDp() })
                .pointerInput(id) {
                    awaitEachGesture {
                        val down = awaitFirstDown(); picked = id; down.consume()
                        while (true) {
                            val e = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!e.pressed) break
                            val by = e.position - e.previousPosition; e.consume()
                            val now = HudLayout.parts[id] ?: break
                            // ekranın dışına çıkmaz
                            val dx = by.x.coerceIn(minOf(0f, -now[0]), maxOf(0f, root.width - now[2])); val dy = by.y.coerceIn(minOf(0f, -now[1]), maxOf(0f, root.height - now[3]))
                            val p = Settings.current.place(id)
                            Settings.preview(Settings.current.withPlace(id, p.copy(x = p.x + dx / root.width, y = p.y + dy / root.height)))
                        }
                    }
                }) {
                androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                    val c = center; val rr = size.minDimension / 2 - 3.dp.toPx()
                    if (!on) {
                        drawCircle(Color(0x18FFFFFF), rr, c)
                        // kesik çember
                        for (i in 0 until 16) drawArc(Color(0xB0F2E8CC), i * 22.5f, 12f, false, Offset(c.x - rr, c.y - rr), androidx.compose.ui.geometry.Size(rr * 2, rr * 2),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
                    } else {
                        drawCircle(Color(0x30FFC94A), rr, c)
                        drawCircle(Color(0xFF15120D), rr, c, style = androidx.compose.ui.graphics.drawscope.Stroke(5.dp.toPx()))
                        drawCircle(Px.Clan, rr, c, style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx()))
                        // dört yöne ok: sürüklenebilir
                        val far = rr - 12.dp.toPx() + 2.dp.toPx() * sin(t * 5f); val w = 6.dp.toPx()
                        for ((ux, uy) in listOf(0f to -1f, 1f to 0f, 0f to 1f, -1f to 0f)) {
                            val tip = Offset(c.x + ux * (far + w), c.y + uy * (far + w)); val back = Offset(c.x + ux * far, c.y + uy * far)
                            drawPath(androidx.compose.ui.graphics.Path().apply {
                                moveTo(tip.x, tip.y); lineTo(back.x - uy * w, back.y + ux * w); lineTo(back.x + uy * w, back.y - ux * w); this.close()   // yalnız close() ekranı kapatırdı
                            }, Color(0xFFFFE9A8))
                        }
                    }
                }
                PT(name, 12.sp, if (on) Px.Clan else Px.Text, Modifier.align(Alignment.BottomCenter).clip(RoundedCornerShape(9.dp)).background(Color(0xE014130F)).padding(horizontal = 8.dp, vertical = 2.dp), maxLines = 1)
            }
            }
        }
        PxPanel(Modifier.align(Alignment.TopCenter).padding(top = 12.dp).width(330.dp), pad = 12.dp) {
            PT("Düğme Yerleşimi", 18.sp, Px.Clan)
            PT("Çemberi sürükleyip yerini seç, boyunu buradan ayarla.", 12.sp, Px.Sub, maxLines = 2)
            Spacer(Modifier.height(6.dp))
            Slider((LAYOUT_PARTS.firstOrNull { it.first == picked }?.second ?: "") + " · " + I18n.t("Boy"), s.place(picked).size, 0.7f, 1.4f, pct = true) { v ->
                Settings.preview(s.withPlace(picked, s.place(picked).copy(size = v)))
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PxButton("Sıfırla", Modifier.weight(1f), Px.Dark, height = 40.dp, size = 13.sp) { Settings.preview(Settings.current.copy(layout = "", joystickSize = 1f)) }
                PxButton("Vazgeç", Modifier.weight(1f), Px.Red, height = 40.dp, size = 13.sp) { close() }
                PxButton("Kaydet", Modifier.weight(1f), Px.Green, height = 40.dp, size = 13.sp) { kept = true; Settings.save(ctx, Settings.current); close() }
            }
        }
    }
}

/** Taşınabilen tuşlar ve düzenleyicideki adları */
private val LAYOUT_PARTS = listOf("move" to "Yürüme", "attack" to "Saldırı", "roll" to "Yuvarlanma")

private val BAG_STEPS = setOf("g4", "g4b", "g4c", "g4d", "g4f", "g4g", "g4h", "g4i", "g5", "g5b")

/** Para gösterimi: 100.000'e kadar tam ("12.345"), sonra kısaltılmış ("123,4 B", "12,50 M", "1,25 Mr") */
fun fmtMoney(n: Long): String = I18n.money(n)

/**
 * Altın + elmas tek kapsülde: genişlik içeriğe göre (100.000 üstü kısaltılır, en geniş hâli ~170 dp), sonda küçük "+"
 * (mağaza). Eskiden iki ayrı 130 dp'lik kapsül haritanın solunu kaplıyordu.
 */
@Composable
private fun CurrencyPill(gold: Long, gems: Long, shop: (() -> Unit)?) {
    Row(Modifier.onGloballyPositioned { r -> com.zenvex.online.game.HudLayout.pillLeft = r.boundsInRoot().left }.height(28.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xD0141310)).border(1.dp, Color(0x55FFD34A), RoundedCornerShape(14.dp))
        .clickable(enabled = shop != null) { shop?.invoke() }.padding(start = 5.dp, end = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon("coin", 18.dp, Px.Clan)
        PT(fmtMoney(gold), 13.sp, Px.Clan, Modifier.padding(start = 3.dp, end = 8.dp), maxLines = 1)
        Icon("gem", 18.dp, Color(0xFF7FE0FF))
        PT(fmtMoney(gems), 13.sp, Color(0xFF7FE0FF), Modifier.padding(start = 3.dp, end = 5.dp), maxLines = 1)
        if (shop != null) Box(Modifier.size(20.dp).clip(RoundedCornerShape(6.dp)).background(Px.Green), contentAlignment = Alignment.Center) { PT("+", 14.sp, Color.White) }
    }
}

/** Mağaza tuşu: kapağı aralık sandık, nabız gibi altın parıltı */
/** Süreli seviye paketi teklifi: en yakın biten paketin geri sayımı (dokununca Mağaza) */
@Composable
private fun OfferStrip(onClick: () -> Unit) {
    val s = com.zenvex.online.game.Store.state.value ?: return
    val offers = s.optJSONArray("offers").objs()
    if (offers.isEmpty()) return
    val skew = remember(s) { s.optLong("now", System.currentTimeMillis()) - System.currentTimeMillis() }
    var now by remember { mutableLongStateOf(System.currentTimeMillis() + skew) }
    LaunchedEffect(skew) { while (true) { now = System.currentTimeMillis() + skew; delay(1000) } }
    val o = offers.filter { it.optLong("ends") > now }.minByOrNull { it.optLong("ends") } ?: return
    val title = s.optJSONArray("products").objs().firstOrNull { it.optString("id") == o.optString("id") }?.optString("title") ?: "Paket"
    val t = rememberTime()
    Spacer(Modifier.height(6.dp))
    Row(Modifier.clip(RoundedCornerShape(5.dp)).background(Color(0xD02A1608))
        .border(1.dp, Px.Orange.copy(alpha = 0.5f + 0.5f * sin(t * 4f)), RoundedCornerShape(5.dp))
        .clickable { onClick() }.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon("crate", 16.dp, Px.Orange)
        Spacer(Modifier.width(5.dp))
        Column {
            PT(title, 11.sp, Px.Text, maxLines = 1)
            PT(fmtClock(o.optLong("ends") - now), 12.sp, Px.Orange)
        }
    }
}

/** Geri sayım: "2g 04:12:09" ya da "04:12:09" */
internal fun fmtClock(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0); val d = s / 86400
    val hms = "%02d:%02d:%02d".format(s % 86400 / 3600, s % 3600 / 60, s % 60)
    return if (d > 0) "$d${com.zenvex.online.game.I18n.t("g")} $hms" else hms
}

@Composable
private fun ShopButton(onClick: () -> Unit) {
    val t = rememberTime()
    val label = com.zenvex.online.game.I18n.t("Mağaza")
    Box(Modifier.size(44.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xCC3A2A12)).border(1.5.dp, Px.Clan.copy(alpha = 0.55f + 0.45f * sin(t * 3f)), RoundedCornerShape(6.dp))
        .semantics { contentDescription = label; role = Role.Button }.clickable { onClick() }, contentAlignment = Alignment.Center) {
        Icon("shop", 32.dp)
    }
}


// =========================================================================== menü
@Composable
internal fun SideMenu(close: () -> Unit, open: (Overlay) -> Unit, toLobby: () -> Unit) {
    Dim(close) {
        PxPanel(Modifier.width(440.dp).clickable(remember { MutableInteractionSource() }, null) {}, pad = 12.dp) {
            PT(GameSession.server.value.title, 22.sp, Px.Clan, Modifier.align(Alignment.CenterHorizontally))
            if (Mode.online) PT(Online.status.value + if (Online.online.value) " · ${Online.playerCount.intValue} oyuncu" else "", 13.sp,
                if (Online.online.value) Px.Name else Px.Sub, Modifier.align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(10.dp))
            val items = listOf(
                Triple("Devam Et", "play", Overlay.None), Triple("Klan", "clan", Overlay.Clan),
                Triple("Profil", "profile", Overlay.Me), Triple("Sıralama", "trophy", Overlay.Top),
                Triple("Sezon Bileti", "crown", Overlay.Pass), Triple("Düğme Yerleşimi", "hand", Overlay.Layout),
                Triple("Kahramanlar", "profile", Overlay.Chars), Triple("Mağaza", "shop", Overlay.Shop),
                Triple("Ayarlar", "gear", Overlay.Settings),
            ).filter { Mode.online || (it.third != Overlay.Clan && it.third != Overlay.Top && it.third != Overlay.Shop) }
            // iki sütun: küçük ekranda da taşmaz
            for (row in items.chunked(2)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for ((label, icon, o) in row) {
                        PxButton(label, Modifier.weight(1f), if (o == Overlay.None) Px.Green else Px.Dark, icon = icon, size = 14.sp, height = 40.dp) { open(o) }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
            PxButton("Lobiye Dön", Modifier.fillMaxWidth(), Px.Red, icon = "exit", size = 17.sp, height = 42.dp) { toLobby() }
        }
    }
}

@Composable
internal fun DeadDialog(respawned: () -> Unit, toLobby: () -> Unit) {
    val hard = GameSession.server.value.hardcore
    Dim {
        PxPanel(Modifier.width(380.dp), pad = 14.dp) {
            PT("ÖLDÜN", 44.sp, Color(0xFFE04040), Modifier.align(Alignment.CenterHorizontally), outline = true, fit = true)
            PT(if (hard) "Hardcore: çantan ölüm yerinde kaldı. Koş, geri al!" else "Ekipmanın sende kalır. Bu bölgenin giriş meydanında doğarsın.",
                14.sp, Px.Sub, Modifier.align(Alignment.CenterHorizontally), maxLines = 2)
            Spacer(Modifier.height(14.dp))
            PxButton("Bölgede Yeniden Doğ", Modifier.fillMaxWidth(), Px.Green, icon = "respawn") { GameSession.cmd("respawn"); respawned() }
            Spacer(Modifier.height(8.dp))
            PxButton("Lobiye Dön", Modifier.fillMaxWidth(), Px.Dark, icon = "exit") { GameSession.cmd("respawn"); toLobby() }
        }
    }
}

// =========================================================================== harita + seyahat

// =========================================================================== köpek
@Composable
internal fun DogDialog(close: () -> Unit) {
    var tick by remember { mutableIntStateOf(0) }
    val d = remember(tick) { GameSession.ui("dog") }
    PxDialog("Köpek", close, 520.dp) {
        val near = d.optBoolean("near")
        if (!d.optBoolean("owned")) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SpriteImage("p/dog0/idle_0_0", Modifier.size(90.dp))   // satılan köpek (zombi köpeği değil)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    PT("Sadık bir yol arkadaşı", 18.sp)
                    PT("Seni takip eder, yakındaki zombilere saldırır. Bayılırsa 30 sn sonra döner.", 13.sp, Px.Sub, maxLines = 3)
                }
            }
            Spacer(Modifier.height(10.dp))
            PxButton("Satın al · ${fmt(d.optInt("price"))} altın", Modifier.fillMaxWidth(), if (near) Px.Green else Px.Dark, icon = "paw", size = 17.sp, enabled = near) {
                val r = GameSession.cmd("dog_buy"); Toaster.show(r.msg, r.ok); tick++
            }
            if (!near) PT("Köpek yalnızca barınaktaki Eğitmen Jack'ten alınır. Barınak haritada işaretli.", 13.sp, Px.Clan, maxLines = 2)
            return@PxDialog
        }
        val dead = d.optDouble("dead")
        PT(if (dead > 0) "Baygın · ${dead.toInt()} sn sonra döner" else "Can: ${d.optDouble("hp").toInt()}", 15.sp, if (dead > 0) Color(0xFFFF8A6A) else Px.Name)
        Spacer(Modifier.height(8.dp))
        val stats = d.optJSONArray("stats").objs()
        for ((i, s) in stats.withIndex()) {
            Row(Modifier.fillMaxWidth().background(Px.Row).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    PT("${s.optString("name")} · Sv ${s.optInt("lv")}/${s.optInt("max")}", 16.sp)
                    PT(when (i) { 0 -> "Isırık hasarı ${s.optDouble("val").toInt()}"; 1 -> "En fazla can ${s.optDouble("val").toInt()}"; else -> "Saniyede +${"%.1f".format(s.optDouble("val"))} can" }, 13.sp, Px.Sub)
                    PxBar(s.optInt("lv") / s.optInt("max", 10).toFloat(), Color(0xFFE0B070), Modifier.width(180.dp), 8.dp)
                }
                if (s.optInt("lv") < s.optInt("max")) PxButton("${fmt(s.optInt("cost"))} altın", color = if (near) Px.Green else Px.Dark, size = 14.sp, height = 38.dp, enabled = near) {
                    val r = GameSession.cmd("dog_up", "stat" to i); Toaster.show(r.msg, r.ok); tick++
                } else PT("EN YÜKSEK", 14.sp, Px.Clan)
            }
            Spacer(Modifier.height(6.dp))
        }
        PT(if (near) "Altın: ${fmt(d.optInt("gold"))}" else "Geliştirme barınaktaki Eğitmen Jack'te yapılır.", 13.sp, Px.Clan)
    }
}

enum class Screen { Splash, Lobby, Settings, Loading, Game }

private val CRAFT_TAB_ICONS = listOf("tab_heal", "tab_potion", "tab_weapon", "tab_gear", "tab_jewel", "tab_material", "tab_vehicle", "tab_base")

fun JSONArray?.objs(): List<JSONObject> = if (this == null) emptyList() else List(length()) { optJSONObject(it) ?: JSONObject() }

// =========================================================================== açılış
/** Yepyeni bir oyuncu mu: lobi yerine doğrudan açılış gecesine girer */
val openingDue get() = !Mode.online && GameSession.hud()[com.zenvex.online.game.Native.OPENING] < 0f

/** Stüdyo kartı: yazı yerinde belirir, altına altın çizgi uzanır, közler yükselir. Arkasında oyun hazırlanır. */
@Composable
fun SplashScreen(done: () -> Unit) {
    val ctx = LocalContext.current
    val age = rememberTime()
    LaunchedEffect(Unit) {
        val from = System.nanoTime()
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { quiet { SpriteCache.get(ctx, "i/wood") } }
        // kahraman çizimlerinin listesi açılınca lobi boş görünmez
        repeat(100) { if (!com.zenvex.online.game.Figures.ready) delay(20) }
        delay((CARD * 1000).toLong() - (System.nanoTime() - from) / 1_000_000)
        done()
    }
    val seen = minOf(age / 0.7f, (CARD - age) / 0.5f).coerceIn(0f, 1f)
    val still = com.zenvex.online.game.Settings.current.reduceMotion
    Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        if (!still) androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            // közler: alttan yükselir, salınır, söner
            for (i in 0 until 46) {
                val seed = (i * 0.6180339f) % 1f; val life = 3.2f + seed * 2.4f
                val k = ((age + 6f + i * 0.41f) % life) / life
                val x = size.width * ((i * 0.7548776f) % 1f) + kotlin.math.sin(age * 1.4f + i) * 14f * density
                val y = size.height * (1.04f - k * (0.55f + seed * 0.4f))
                val a = seen * (1f - k) * minOf(1f, k * 6f)
                drawCircle(Color(0xFFFF7A2A), (5f + 5f * seed) * density, androidx.compose.ui.geometry.Offset(x, y), a * 0.10f)
                drawCircle(Color(0xFFFFC070), (1f + 1.1f * seed) * density, androidx.compose.ui.geometry.Offset(x, y), a * 0.9f)
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            PT("Eaquel Studios", 44.sp, Color(0xFFFFE2A8).copy(alpha = seen), raw = true)
            Spacer(Modifier.height(10.dp))
            Box(Modifier.width(300.dp * androidx.compose.animation.core.FastOutSlowInEasing.transform(((age - 0.35f) / 0.9f).coerceIn(0f, 1f))).height(2.dp).background(Color(0xFFC98A3A).copy(alpha = seen)))
            Spacer(Modifier.height(12.dp))
            PT("Presents", 18.sp, Color.White.copy(alpha = 0.78f * minOf(seen, ((age - 0.9f) / 0.6f).coerceIn(0f, 1f))), raw = true)
        }
    }
}
private const val CARD = 3.4f

/** Açılışın sonunda Kök adını sorar; ad verilince bugünün dünyasına uyanılır */
@Composable
private fun NamePrompt(done: () -> Unit) {
    var nick by remember { mutableStateOf("") }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val seen = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) { seen.animateTo(1f, androidx.compose.animation.core.tween(900)) }
    fun go() {
        if (nick.trim().length < 3) return
        focus.clearFocus(); keyboard?.hide()
        done()
        Account.rename(nick) { e -> if (e != null) Toaster.show(e, false) }
    }
    Box(Modifier.fillMaxSize().alpha(seen.value).background(androidx.compose.ui.graphics.Brush.radialGradient(listOf(Color(0x1A000000), Color(0xC0000000)))).imePadding(), contentAlignment = Alignment.BottomCenter) {
        // sahnenin ortası açık kalır: kahraman ve kapının ışığı görünür
        Column(Modifier.padding(bottom = 30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            PT("O hâlde bana adını söyle.", 26.sp, Color(0xFF9AF0CC), Modifier.fillMaxWidth().padding(horizontal = 24.dp), align = TextAlign.Center, maxLines = 2, outline = true)
            Spacer(Modifier.height(6.dp))
            PT("Unutma diye değil. Unutmayayım diye.", 15.sp, Color(0xCCFFFFFF), Modifier.fillMaxWidth().padding(horizontal = 24.dp), align = TextAlign.Center, maxLines = 2)
            Spacer(Modifier.height(18.dp))
            Row(Modifier.width(430.dp), verticalAlignment = Alignment.CenterVertically) {
                Field(nick, { if (it.length <= 16) nick = it }, "İsim (3-16)", Modifier.weight(1f)) { go() }
                Spacer(Modifier.width(10.dp))
                PxButton("Adım Bu", Modifier.width(140.dp), Px.Green, size = 17.sp, height = 46.dp, enabled = nick.trim().length >= 3) { go() }
            }
        }
    }
}

@Composable
@Suppress("DEPRECATION") // durum tabanlı alan, çağıranın süzdüğü metni (uzunluk, rakam) geri yazamıyor
fun Field(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, multiline: Boolean = false, onDone: (() -> Unit)? = null) {
    // siyah yarı saydam zemin, beyaz yazı, piksel kenar; çok satırlıda yükseklik çağıranda
    Box((if (multiline) modifier else modifier.height(44.dp)).clip(RoundedCornerShape(3.dp)).background(Color(0x99000000)).border(2.dp, Color(0xFF15140F), RoundedCornerShape(3.dp))
        .padding(2.dp).border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(2.dp)).padding(horizontal = 10.dp, vertical = if (multiline) 6.dp else 0.dp),
        contentAlignment = if (multiline) Alignment.TopStart else Alignment.CenterStart) {
        if (value.isEmpty()) PT(hint, 14.sp, Color(0x99FFFFFF), maxLines = if (multiline) 3 else 1)
        BasicTextField(value, onChange, singleLine = !multiline, textStyle = TextStyle(color = Color.White, fontSize = 15.sp, fontFamily = PixelFont, fontFeatureSettings = NO_LIGA),
            cursorBrush = SolidColor(Color.White), modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(imeAction = if (multiline) ImeAction.Default else ImeAction.Done), keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }))
    }
}

val TIPS = listOf(
    "İpucu: Saldırı joystiğini çevirdiğin yöne vurursun; bırakınca durursun.",
    "İpucu: 10. seviyede Büyücü Aldric seni şehre ışınlar. Şehirdeki güvenli bölgede keskin nişancılar seni korur.",
    "İpucu: Toksik zombiler öldüklerinde zehir bulutu bırakır. Panzehir taşı!",
    "İpucu: Karanlık zombiler geceleri daha sık çıkar ve ışınlanır.",
    "İpucu: Çalışma tezgâhında kask, yelek, bot ve çanta üretebilirsin.",
    "İpucu: Titan'ı yenersen Titan Parçası düşer: efsanevi Titan setinin malzemesi.",
    "İpucu: Araçlar yakıt harcar; çantadaki benzin otomatik kullanılır.",
)

@Composable
fun LoadingScreen(world: LiveWorld, back: () -> Unit = {}, done: () -> Unit) {
    val ctx = LocalContext.current
    val t = rememberTime()
    var p by remember { mutableStateOf(0f) }
    var err by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    val tip = remember { TIPS.random() }
    // açılış gecesine stüdyo kartının karanlığından girilir: çubuk ve ipucu gösterilmez
    val dark = remember { openingDue }
    LaunchedEffect(attempt) {
        err = null; p = 0f
        // çevrimdışı ilk açılış: adını gecenin sonunda söyleyecek
        if (!Mode.online && !Account.loggedIn) kotlinx.coroutines.suspendCancellableCoroutine<Unit> { c ->
            Account.register("Nöbetçi") { e -> if (e != null) err = e; if (c.isActive) c.resumeWith(Result.success(Unit)) }
        }
        // 1) sunucu oturumu: kayıt sunucudan gelir; bağlantı / bakım / yasak varsa oyuna girilmez
        val data = kotlinx.coroutines.suspendCancellableCoroutine<String?> { c ->
            com.zenvex.online.game.Session.start(ctx, GameSession.server.value.id) { d, e ->
                if (e != null) err = e
                if (c.isActive) c.resumeWith(Result.success(if (e == null) d.orEmpty() else null))
            }
        }
        if (data == null) return@LaunchedEffect
        // çevrimdışı kayıt zaten açık; dünya lobide çizilirken yeniden kurulmaz
        if (Mode.online) GameSession.openFromServer(data)
        // bağlantı kopmuşsa oyuncu kaldığı yerde değil başlangıç ormanında (kamp) doğar
        if (com.zenvex.online.game.Session.takeLost(ctx)) GameSession.cmd("to_camp")
        p = 0.15f
        val groups = listOf("world", "items", "gear", "vehicles", "npcs", "zombie_walker", "zombie_runner", "zombie_dog",
            "zombie_toxic", "zombie_dark", "zombie_tank", "zombie_mystery")
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            GameSession.awaitTextures()
            groups.forEachIndexed { i, g -> quiet { Atlas.get(ctx).preload(g) }; p = 0.15f + 0.85f * (i + 1f) / groups.size }
        }
        Online.start(Account.name.value.ifEmpty { GameSession.ui("profile").optString("name") }, GameSession.ui("profile").optString("tag_name"))
        com.zenvex.online.game.Events.onSessionStart()
        while (world.view == null) delay(30)
        done()
    }
    if (dark && err == null) { Box(Modifier.fillMaxSize().background(Color.Black)); return }
    // kampın canlı görüntüsü arkada kalır, oyuna kesintisiz geçilir
    Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color(0xE6090807)))) {
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            PT(GameSession.server.value.title, 26.sp, Px.Clan, outline = true)
            Spacer(Modifier.height(10.dp))
            val e = err
            if (e != null) {
                PT(e, 17.sp, Color(0xFFFF7A6A), maxLines = 2, align = TextAlign.Center)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PxButton("Tekrar Dene", height = 44.dp, size = 16.sp, icon = "refresh") { attempt++ }
                    PxButton("Lobiye Dön", color = Px.Dark, height = 44.dp, size = 16.sp) { back() }
                }
            } else {
                PT(if (p < 0.15f && Mode.online) "Sunucuya Bağlanılıyor…" else "Dünya Yükleniyor…", 15.sp, Px.Sub)
                Spacer(Modifier.height(6.dp))
                PxBar(p, Px.Green, Modifier.width(420.dp), 14.dp)
            }
            Spacer(Modifier.height(10.dp))
            PT(tip, 14.sp, Px.Text, align = TextAlign.Center, maxLines = 2)
        }
    }
}

private val RARITY_NAMES = listOf("Sıradan", "Nadir", "Destansı", "Efsanevi", "Sezonluk")
private val KIND_NAMES = mapOf("Material" to "Malzeme", "Consumable" to "Tüketilebilir", "Ammo" to "Mermi", "Weapon" to "Silah", "Helmet" to "Kask",
    "Jacket" to "Ceket", "Boots" to "Bot", "Bag" to "Çanta", "Pants" to "Pantolon", "Ring" to "Yüzük", "Necklace" to "Kolye", "Currency" to "Para", "Tool" to "Alet")



// =========================================================================== üretim
/**
 * Üretim: üstte sekmeler (Şifa, İksir, Silah Ve Alet, Ekipman, Takı, Malzeme, Araç, Üs), solda sekmenin tarifleri
 * (aynı eşyanın farklı tarifleri tek satırda), sağda seçili eşya: Üret tuşları en üstte (kaydırmadan görünür),
 * altında malzemeler ve her malzemenin nereden çıktığı.
 *
 * V12.1: iki ayrı ekran. [bench] false → El Üretimi (çanta ve HUD'dan; yalnız elle yapılan tarifler), true → Tezgâh
 * (tezgâha dokununca; yalnız tezgâh tarifleri). Bir ekrandaki tarif diğerinde görünmez; boş sekmeler gizlenir.
 */
@Composable
fun CraftScreen(back: () -> Unit, bench: Boolean = false) {
    var tick by remember { mutableIntStateOf(0) }
    // V21: görev malzeme verince (ya da dışarıdan değişince) ekran kapanıp açılmadan güncellensin: 700 ms'de bir yenilenir
    var qtick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(700); qtick++ } }
    val data = remember(tick, qtick) { GameSession.ui(if (bench) "craft_bench" else "craft") }
    val all = data.optJSONArray("recipes").objs()
    val tabNames = data.optJSONArray("tabs")?.let { a -> List(a.length()) { a.optString(it) } } ?: emptyList()
    // yalnız tarif olan sekmeler (sekme numarası korunur)
    val tabs = tabNames.withIndex().filter { (i, _) -> all.any { it.optInt("tab") == i } }
    var tab by remember { mutableIntStateOf(tabs.firstOrNull()?.index ?: 0) }
    var onlyCan by remember { mutableStateOf(false) }
    var selId by remember { mutableStateOf<String?>(null) }
    var variant by remember { mutableIntStateOf(0) }
    val list = all.filter { it.optInt("tab") == tab && (!onlyCan || it.optBoolean("can")) }
    val r = list.firstOrNull { it.optJSONObject("out")?.optString("id") == selId } ?: list.firstOrNull()
    val near = data.optBoolean("near_bench")

    // öğretici: hangi sekme, hangi tarif, hangi düğme (adıma göre)
    val tutR = remember { androidx.compose.runtime.mutableStateMapOf<String, androidx.compose.ui.geometry.Rect>() }
    // V19: rehber ve ana görevlerin bütün üretim adımları (Silas'ın motosiklet parçaları dahil): sekme tarifin kendisinden
    // görev değişince (teslim, yeni görev) ekran kapanıp açılmadan güncellensin
    val craftWant = remember(tick, qtick) { Tut.craftWant() }
    val tutWant: Pair<Int, String>? = craftWant?.let { (id, _) ->
        all.firstOrNull { it.optJSONObject("out")?.optString("id") == id }?.let { it.optInt("tab") to id }
    }
    // istenen tarif bu ekranda değil (el ↔ tezgâh): nereye gidileceği söylenir
    val wrongPlace = craftWant != null && tutWant == null

    fun craft(v: JSONObject, n: Int) {
        val res = GameSession.cmd("craft", "i" to v.optInt("i"), "n" to n)
        Toaster.show(res.msg, res.ok); tick++
        if (res.ok) com.zenvex.online.game.Audio.play("craft")
    }

    Box(Modifier.fillMaxSize()) {
    PxFrame(if (bench) "Tezgâh" else "El Üretimi", "craft", back, right = {
        PxButton(if (onlyCan) "Yapılabilenler" else "Hepsi", height = 36.dp, size = 12.sp, color = if (onlyCan) Px.Green else Px.Dark, icon = "check") {
            onlyCan = !onlyCan
        }
        Spacer(Modifier.width(8.dp))
        if (bench) {
            val left = data.optDouble("temp_left", -1.0)
            when {
                // üsteki kalıcı tezgâh çantaya geri alınabilir
                data.optBoolean("own_bench") -> PxButton("Tezgâhı Kaldır", height = 36.dp, size = 12.sp, color = Px.Red, icon = "hammer") {
                    val res = GameSession.cmd("pickup_bench"); Toaster.show(res.msg, res.ok); if (res.ok) back()
                }
                left > 0 -> PT("Tezgâh ${(left / 60).toInt()}:${"%02d".format((left % 60).toInt())} Daha Durur", 13.sp, Px.Clan)
                !near -> PT("Tezgâhtan Uzaklaştın", 13.sp, Px.Hard)
            }
        } else PT("Gelişmiş Tarifler Tezgâhta", 13.sp, Px.Sub)
    }, bg = "bg_craft") {
        // sekmeler (her sekmede yapılabilir tarif sayısı)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            tabs.forEach { (i, name) ->
                val ready = all.count { it.optInt("tab") == i && it.optBoolean("can") }
                val on = i == tab
                Row(Modifier.tutRect(tutR, "tab$i").height(36.dp).clip(RoundedCornerShape(3.dp)).background(if (on) Color(0xE6524428) else Color(0xCC23221D))
                    .border(2.dp, if (on) Px.Clan else Px.Edge, RoundedCornerShape(3.dp))
                    .clickable { com.zenvex.online.game.Audio.play("click", bus = com.zenvex.online.game.Audio.Bus.Ui); tab = i; selId = null; variant = 0 }
                    .padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    // V13 sekme simgeleri (Rust sekme sırası: şifa, iksir, silah, ekipman, takı, malzeme, araç, üs)
                    CRAFT_TAB_ICONS.getOrNull(i)?.let {
                        ArtImage(it, Modifier.size(24.dp).alpha(if (on) 1f else 0.6f)); Spacer(Modifier.width(6.dp))
                    }
                    PT(name, 13.sp, if (on) Px.Text else Px.Sub)
                    if (ready > 0) { Spacer(Modifier.width(6.dp)); PT("$ready", 11.sp, Px.Green) }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PxPanel(Modifier.weight(1f).fillMaxHeight(), color = Color(0xB4201F1C), pad = 6.dp) {
                if (list.isEmpty()) PT(if (onlyCan) "Bu Sekmede Şu An Yapabileceğin Bir Şey Yok" else "Tarif Yok", 13.sp, Px.Sub)
                val listState = androidx.compose.foundation.lazy.rememberLazyListState()
                // öğretici: istenen tarif listede görünmüyorsa oraya kaydır (görünmeyen satır işaretlenemez)
                val wantIdx = tutWant?.takeIf { it.first == tab }?.let { w -> list.indexOfFirst { it.optJSONObject("out")?.optString("id") == w.second } } ?: -1
                LaunchedEffect(wantIdx, tab) { if (wantIdx >= 0) listState.animateScrollToItem(wantIdx) }
                LazyColumn(Modifier.fillMaxSize(), listState, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(list.size) { k ->
                        val g = list[k]
                        val out = g.optJSONObject("out") ?: JSONObject()
                        val on = g === r
                        Row(Modifier.tutRect(tutR, "rec:" + out.optString("id")).fillMaxWidth().clip(RoundedCornerShape(3.dp)).background(if (on) Color(0x80524428) else Color(0x40000000))
                            .clickable { selId = out.optString("id"); variant = 0 }.padding(5.dp), verticalAlignment = Alignment.CenterVertically) {
                            PxSlot(out, 42.dp)
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                PT(out.optString("name"), 14.sp, Pal.rarity(out.optInt("rarity")))
                                val vs = g.optJSONArray("variants").objs()
                                PT(when {
                                    vs.size > 1 -> "${vs.size} Farklı Tarif"
                                    bench -> "Tezgâhta"
                                    else -> "Her Yerde"
                                } + if (g.optInt("have") > 0) " · Çantada ${g.optInt("have")}" else "", 11.sp, Px.Sub)
                            }
                            if (g.optBoolean("can")) Icon("check", 20.dp, Px.Green)
                        }
                    }
                }
            }
            PxPanel(Modifier.width(340.dp).fillMaxHeight(), color = Color(0xC0201F1C), pad = 8.dp) {
                if (r != null) {
                    val out = r.optJSONObject("out") ?: JSONObject()
                    val vs = r.optJSONArray("variants").objs()
                    val v = vs.getOrNull(variant) ?: vs.firstOrNull() ?: JSONObject()
                    val can = v.optBoolean("can")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PxSlot(out, 52.dp)
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            PT(out.optString("name"), 15.sp, Pal.rarity(out.optInt("rarity")))
                            PT("${RARITY_NAMES.getOrElse(out.optInt("rarity")) { "" }} · ×${v.optInt("count", 1)} · Çantada ${r.optInt("have")}", 11.sp, Px.Sub)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    // tuşlar her zaman görünür (malzeme listesi uzasa da kaydırma gerekmez)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PxButton("Üret", Modifier.weight(1f).tutRect(tutR, "make"), color = Px.Green, icon = "craft", height = 40.dp, size = 14.sp, enabled = can) { craft(v, 1) }
                        // çoklu üretim: her biri ayrı sayılır (görev, sezon bileti, sıralama); malzeme yetmeyen tuş kapalı
                        val max = v.optInt("max", if (can) 1 else 0)
                        for (n in listOf(5, 10, 25, 50)) {
                            PxButton("×$n", Modifier.width(46.dp), color = Px.Blue, height = 40.dp, size = 12.sp, enabled = can && max >= n) { craft(v, n) }
                        }
                    }
                    if (!can) {
                        Spacer(Modifier.height(4.dp))
                        PT(if (v.optBoolean("bench") && !near) "Tezgâhın Yanına Dön" else "Malzemeler Eksik", 12.sp, Px.Hard)
                    }
                    if (vs.size > 1) {
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            vs.forEachIndexed { i, o ->
                                val on = i == variant
                                Box(Modifier.height(28.dp).clip(RoundedCornerShape(3.dp)).background(if (on) Color(0xE6524428) else Color(0xCC23221D))
                                    .border(1.dp, if (o.optBoolean("can")) Px.Green else Px.Edge, RoundedCornerShape(3.dp))
                                    .clickable { variant = i }.padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                                    PT("Tarif ${i + 1}", 12.sp, if (on) Px.Text else Px.Sub)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    PT("Malzemeler", 13.sp, Px.Clan)
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        for (inp in v.optJSONArray("inputs").objs()) {
                            val ok = inp.optInt("have") >= inp.optInt("need")
                            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                ItemSlot(inp.optString("id"), 0, 0, 34.dp)
                                Spacer(Modifier.width(6.dp))
                                Column(Modifier.weight(1f)) {
                                    PT(inp.optString("name"), 13.sp)
                                    PT(inp.optString("src"), 10.sp, Px.Sub, maxLines = 2)
                                }
                                PT("${inp.optInt("have")}/${inp.optInt("need")}", 13.sp, if (ok) Px.Green else Px.Hard)
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        PT(out.optString("desc"), 11.sp, Px.Sub, maxLines = 5)
                    }
                }
            }
        }
    }
    if (wrongPlace) TutLayer(emptyList(), if (craftWant.second) "Görevin istediği eşya tezgâhta yapılır: bu ekranı kapat, haritada işaretli tezgâha git ve ona dokun."
        else "Görevin istediği eşya el üretiminde: bu ekranı kapat, çantadaki Üret düğmesine bas.", cardStart = 200, cardEnd = 280)
    // öğretici: sekme → tarif → Üret düğmesi sırasıyla parlar
    if (tutWant != null) {
        val (wantTab, wantId) = tutWant
        val tg = ArrayList<TutTarget>()
        val text: String
        val shown = r?.optJSONObject("out")?.optString("id")
        when {
            tab != wantTab -> {
                tg += TutTarget(tutR["tab$wantTab"], "Önce Bu Sekme", below = true)
                text = when (wantTab) {
                    0 -> "Üstteki parlayan Şifa sekmesine dokun: tarifler sekmelere ayrılmıştır, bandaj Şifa'dadır."
                    2 -> "Üstteki parlayan Silah Ve Alet sekmesine dokun: tarifler sekmelere ayrılmıştır, alet ve silahlar burada."
                    else -> "Üstteki parlayan sekmeye dokun: tarifler sekmelere ayrılmıştır, görevin istediği tarif o sekmede."
                }
            }
            shown != wantId -> {
                tg += TutTarget(tutR["rec:$wantId"], "Bunu Seç")
                text = "Soldaki listeden parlayan tarife dokun: sağda malzemeler ve Üret düğmesi açılır."
            }
            else -> {
                tg += TutTarget(tutR["make"], "Üret'e Bas", below = true)
                text = "Malzemeler yeşilse Üret'e bas. Altta her malzemenin nereden çıktığı yazar. ×5, ×10 çoklu üretimdir."
            }
        }
        TutLayer(tg, text, cardStart = 200, cardEnd = 280)
    }
    }
}

// =========================================================================== gezgin tüccar
/**
 * Gezgin Tüccar Marco: Satın Al (bu gelişin malları), Sat (miktar seçerek), Olasılıklar (tüm mallar tek ekranda).
 * V15: tüccarda elmas yok; gerçek para ürünleri Mağaza'da ([openStore]).
 */
@Composable
fun MerchantScreen(back: () -> Unit, openStore: () -> Unit) {
    var tick by remember { mutableIntStateOf(0) }
    var tab by remember { mutableIntStateOf(0) }
    var ask by remember { mutableStateOf<AmountAsk?>(null) }
    val data = remember(tick) { GameSession.ui("merchant") }
    // öğretici "Eşya Sat": Sat sekmesi ve satış düğmesi işaretlenir (görev değişince ekran da güncellensin)
    var qtick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(700); qtick++ } }
    val tutSell = remember(tick, qtick) { Tut.step() == "g6s" }
    MerchantView(data, tab, { tab = it }, back, openStore, tutSell = tutSell,
        buy = { o -> val r = GameSession.cmd("buy", "i" to o.optInt("i"), "n" to 1); Toaster.show(r.msg, r.ok); tick++; if (r.ok) com.zenvex.online.game.Audio.play("coin") },
        sell = { o ->
            val n = o.optInt("count")
            val name = o.optJSONObject("item")?.optString("name") ?: ""
            if (n > 1) ask = AmountAsk("sell", o.optInt("slot"), n, n, "$name Sat · Tanesi ${o.optInt("price")} Altın")
            else { val r = GameSession.cmd("sell", "slot" to o.optInt("slot"), "n" to 1); Toaster.show(r.msg, r.ok); tick++ }
        })
    ask?.let { a ->
        AmountDialog(a, { ask = null }) { k ->
            val r = GameSession.cmd("sell", "slot" to a.slot, "n" to k); Toaster.show(r.msg, r.ok)
            if (r.ok) com.zenvex.online.game.Audio.play("coin")
            ask = null; tick++
        }
    }
}

@Composable
internal fun MerchantView(data: JSONObject, tab: Int, setTab: (Int) -> Unit, back: () -> Unit, openStore: () -> Unit,
                          buy: (JSONObject) -> Unit, sell: (JSONObject) -> Unit, tutSell: Boolean = false) {
    val tutR = remember { androidx.compose.runtime.mutableStateMapOf<String, androidx.compose.ui.geometry.Rect>() }
    // satış öğreticisinde işaretlenecek eşya: önce kumaş (görev çantaya koyar), yoksa ilk satılabilir eşya
    val sellList = data.optJSONArray("sell").objs()
    val tutItem = if (!tutSell) null else (sellList.firstOrNull { it.optJSONObject("item")?.optString("id") == "cloth" } ?: sellList.firstOrNull())
    Box(Modifier.fillMaxSize()) {
    ScreenFrame("Gezgin Tüccar Marco", "shop", back, right = {
        Chip("coin", fmt(data.optInt("gold")), Pal.Gold); Spacer(Modifier.width(8.dp))
        if (Mode.online) GButton("Mağaza", tone = Tone.Blue, icon = "crate", height = 34.dp, size = 12.sp) { openStore() }
    }) {
        Tabs(listOf("shop" to "Satın Al", "coin" to "Sat", "star" to "Olasılıklar"), tab, rects = tutR) { setTab(it) }
        Spacer(Modifier.height(10.dp))
        val next = data.optDouble("next").toInt()
        when (tab) {
            0 -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                // V12.2 gezgin tüccar: bu gelişin malları (gelme olasılığı, stok), süre
                val left = "%d:%02d".format(next / 60, next % 60)
                T("Marco her gelişinde başka mallar getirir. $left sonra kamyonetiyle başka bir karakola gider.", 13.sp, Pal.Sub)
                Spacer(Modifier.height(8.dp))
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (o in data.optJSONArray("buy").objs()) {
                        val it = o.optJSONObject("item") ?: JSONObject()
                        val locked = o.optBoolean("locked")
                        val left = o.optInt("left")
                        Column(Modifier.width(150.dp).glass(16.dp, Pal.rarity(it.optInt("rarity"))).padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            ItemSlot(it.optString("id"), 0, it.optInt("rarity"), 70.dp)
                            T(it.optString("name"), 13.sp, Pal.rarity(it.optInt("rarity")), bold = true, maxLines = 1)
                            T("Gelme Olasılığı %${o.optInt("chance")}", 11.sp, Pal.Sub, maxLines = 1)
                            T("Stok $left", 11.sp, if (left > 0) Pal.Gold else Pal.Sub, maxLines = 1)
                            Spacer(Modifier.height(6.dp))
                            if (locked) GButton("Sv ${o.optInt("req")}", Modifier.fillMaxWidth(), Tone.Dark, icon = "lock", height = 34.dp, size = 12.sp) {}
                            else if (left == 0) GButton("Tükendi", Modifier.fillMaxWidth(), Tone.Dark, height = 34.dp, size = 12.sp) {}
                            else GButton("${o.optInt("price")}", Modifier.fillMaxWidth(), if (o.optBoolean("afford")) Tone.Gold else Tone.Dark, icon = "coin", height = 34.dp, size = 13.sp) {
                                buy(o)
                            }
                        }
                    }
                }
            }
            1 -> Column(Modifier.fillMaxSize()) {
                T("Dokun, kaç tane satacağını seç. Satış fiyatı eşyanın değerinin %${(35 + data.optDouble("bonus") * 100).toInt()}'i.", 12.sp, Pal.Sub)
                Spacer(Modifier.height(6.dp))
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val list = data.optJSONArray("sell").objs()
                    if (list.isEmpty()) T("Satacak eşyan yok.", 14.sp, Pal.Sub)
                    for (o in list) {
                        val it = o.optJSONObject("item") ?: JSONObject()
                        val n = o.optInt("count")
                        Column(Modifier.width(150.dp).glass(16.dp).padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            ItemSlot(it.optString("id"), n, it.optInt("rarity"), 70.dp)
                            T(it.optString("name"), 13.sp, bold = true, maxLines = 1)
                            T(if (n > 1) "Hepsi: ${fmt(o.optInt("price") * n)}" else " ", 11.sp, Pal.Sub, maxLines = 1)
                            Spacer(Modifier.height(4.dp))
                            GButton("+${o.optInt("price")}", Modifier.fillMaxWidth().then(if (o === tutItem) Modifier.tutRect(tutR, "sell") else Modifier),
                                Tone.Green, icon = "coin", height = 34.dp, size = 13.sp, sub = "tanesi") { sell(o) }
                        }
                    }
                }
            }
            // tüm mallar tek ekranda: getirdikleri yeşil çerçeveli, olasılığa göre sıralı
            else -> Column(Modifier.fillMaxSize()) {
                T("Marco'nun her gelişte getirebileceği mallar ve gelme olasılıkları. Yeşil olanlar şu an tezgâhında.", 12.sp, Pal.Sub)
                Spacer(Modifier.height(6.dp))
                val here = data.optJSONArray("buy").objs().map { it to true }
                val away = data.optJSONArray("missing").objs().map { it to false }
                val all = (here + away).sortedByDescending { it.first.optInt("chance") }
                // sütun sayısı mal sayısına göre: en çok 7 sıra, kaydırma yok
                val cols = ((all.size + 6) / 7).coerceIn(4, 6)
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp), maxItemsInEachRow = cols) {
                    for ((o, on) in all) {
                        val it = o.optJSONObject("item") ?: JSONObject()
                        Row(Modifier.weight(1f).height(29.dp).glass(8.dp, if (on) Pal.Green else null).padding(horizontal = 5.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            ItemSlot(it.optString("id"), 0, it.optInt("rarity"), 22.dp)
                            Spacer(Modifier.width(5.dp))
                            T(it.optString("name"), 11.sp, Pal.rarity(it.optInt("rarity")), maxLines = 1, modifier = Modifier.weight(1f))
                            T("%${o.optInt("chance")}", 12.sp, if (on) Pal.Green else Pal.Gold, bold = true)
                        }
                    }
                    // son sıra boş hücrelerle tamamlanır (tek kalan mal tüm satıra yayılmaz)
                    repeat((cols - all.size % cols) % cols) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
    if (tutSell) {
        when {
            tab != 1 -> TutLayer(listOf(TutTarget(tutR["tab1"], "Sat'a Dokun", below = true)),
                "Üstteki parlayan Sat sekmesine dokun: çantandaki satılabilir eşyalar orada.", cardStart = 380, cardEnd = 200)
            tutItem == null -> TutLayer(emptyList(), "Satacak eşyan yok. Biraz malzeme topla ya da görevin verdiği kumaşı bekle.", cardStart = 380, cardEnd = 200)
            else -> TutLayer(listOf(TutTarget(tutR["sell"], "Sat'a Bas", below = true)),
                "Parlayan eşyanın altın düğmesine bas; birden fazlaysa kaç tane satacağını seçersin.", cardStart = 380, cardEnd = 200)
        }
    }
    }
}

// =========================================================================== görevler
@Composable
fun QuestsScreen(back: () -> Unit, inGame: Boolean = false) {
    val q = remember { GameSession.ui("quests") }
    QuestsView(q, back, inGame)
}

@Composable
internal fun QuestsView(q: JSONObject, back: () -> Unit, inGame: Boolean = false) {
    // yenilenme sayacı sunucu saatiyle (Türkiye gece yarısı / Pazartesi)
    var now by remember { mutableLongStateOf(com.zenvex.online.game.Pass.now()) }
    LaunchedEffect(Unit) { while (true) { delay(1000); now = com.zenvex.online.game.Pass.now() } }
    var book by remember { mutableStateOf(false) }
    PxFrame("Görevler", "quest", back) {
        if (book) StoryBook(inGame, back = { book = false }, watch = back)
        else Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PxPanel(Modifier.weight(1.2f).fillMaxHeight(), pad = 10.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PT("Hikâye", 16.sp, Px.Clan, Modifier.weight(1f))
                    PxButton("Hikâye Defteri", color = Px.Panel, height = 34.dp, size = 13.sp) { book = true }
                }
                Spacer(Modifier.height(6.dp))
                val st = q.optJSONArray("story").objs()
                if (st.isEmpty()) PT("Tüm Görevleri Tamamladın. Efsanesin!", 15.sp, Px.Name)
                for (m in st) {
                    val on = m.optBoolean("on"); val ready = m.optBoolean("ready")
                    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp).pxPanel(Px.PanelDark).padding(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(18.dp).background(if (m.optBoolean("guide")) Px.Blue else Color(0xFFB08A2A)), contentAlignment = Alignment.Center) {
                                PT(if (ready) "?" else "!", 13.sp)
                            }
                            Spacer(Modifier.width(8.dp))
                            PT(m.optString("title"), 17.sp, if (ready) Px.Clan else Px.Text, Modifier.weight(1f))
                            PT(if (m.optBoolean("guide")) "Rehber" else m.optString("giver"), 12.sp, Px.Sub)
                        }
                        Spacer(Modifier.height(4.dp))
                        val txt = when {
                            ready -> "Tamamlandı! ${m.optString("giver")} İle Konuşup Teslim Et."
                            on -> m.optString("hint")
                            m.has("x") -> "${m.optString("giver")} İle Konuşarak Görevi Al."
                            else -> "${m.optInt("min_level")}. Seviyede Açılır."
                        }
                        PT(txt, 13.sp, if (ready) Px.Name else Px.Sub, maxLines = 2)
                        if (on) {
                            Spacer(Modifier.height(5.dp))
                            PxBar(m.optInt("n") / m.optInt("goal", 1).toFloat(), if (ready) Px.GreenHi else Px.Orange, Modifier.fillMaxWidth(), 12.dp)
                            PT("${m.optInt("n")} / ${m.optInt("goal")}", 12.sp, Px.Sub)
                        }
                    }
                }
            }
            PxPanel(Modifier.weight(1f).fillMaxHeight(), pad = 10.dp) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    for ((key, title, reset) in listOf(Triple("daily", "Kamp Panosu", nextDay(now)), Triple("weekly", "Haftalık Görevler", nextWeek(now)))) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PT(title, 16.sp, Px.Clan, Modifier.weight(1f))
                            Icon("calendar", 14.dp, Px.Orange)
                            Spacer(Modifier.width(4.dp))
                            PT("Yenilenmeye ${fmtLeft(reset - now)}", 12.sp, Px.Orange)
                        }
                        val jobs = q.optJSONArray(key).objs(); val finished = jobs.count { it.optBoolean("done") }
                        // panodan istediğin üç iş: üçü bitince ötekiler söner
                        val full = key == "daily" && finished >= 3
                        PT(if (key == "daily") (if (full) "Bugünkü Üç İşi Bitirdin" else "İstediğin Üçünü Yap: $finished / 3") else "Sezon Bileti XP'si Verir", 11.sp, if (full) Px.Name else Px.Sub)
                        Spacer(Modifier.height(6.dp))
                        for (d in jobs) {
                            val done = d.optBoolean("done")
                            if (full && !done) continue
                            Column(Modifier.fillMaxWidth().padding(bottom = 6.dp).pxPanel(if (done) Color(0xF0243A20) else Px.PanelDark).padding(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    PT(d.optString("title"), 14.sp, if (done) Px.Name else Px.Text, Modifier.weight(1f))
                                    if (done) Icon("check", 18.dp, Px.Name)
                                }
                                PxBar(d.optInt("progress") / d.optInt("goal", 1).toFloat(), if (done) Px.GreenHi else Px.Blue, Modifier.fillMaxWidth().padding(vertical = 3.dp), 9.dp)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    PT("${fmt(d.optInt("progress"))}/${fmt(d.optInt("goal"))}", 11.sp, Px.Sub)
                                    PT("+${fmt(d.optInt("gold"))} Altın", 11.sp, Px.Clan)
                                    PT("+${fmt(d.optInt("xp"))} XP", 11.sp, Px.Level)
                                    PT("+${fmt(d.optInt("pass_xp"))} Bilet XP", 11.sp, Px.Orange)
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                }
            }
        }
    }
}

/** Hikâye defteri: yedi perdenin ilerlemesi ve görülen sahneler; sahneye dokununca oyunda yeniden oynar */
@Composable
private fun StoryBook(playing: Boolean, back: () -> Unit, watch: () -> Unit) {
    val q = remember { GameSession.ui("scenes") }
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PxPanel(Modifier.weight(1f).fillMaxHeight(), pad = 10.dp) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                PT("Perdeler", 16.sp, Px.Clan)
                Spacer(Modifier.height(6.dp))
                q.optJSONArray("acts").objs().forEachIndexed { i, a ->
                    val done = a.optInt("done"); val all = a.optInt("all", 1)
                    Column(Modifier.fillMaxWidth().padding(bottom = 6.dp).pxPanel(Px.PanelDark).padding(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PT("${i + 1}. ", 15.sp, Px.Sub, raw = true)
                            PT(a.optString("name"), 15.sp, if (done >= all) Px.Name else Px.Text, Modifier.weight(1f))
                            PT(a.optString("place"), 12.sp, Px.Sub)
                        }
                        PxBar(done / all.toFloat(), if (done >= all) Px.GreenHi else Px.Orange, Modifier.fillMaxWidth().padding(top = 4.dp), 9.dp)
                    }
                }
            }
        }
        PxPanel(Modifier.weight(1.2f).fillMaxHeight(), pad = 10.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PT("Sahneler", 16.sp, Px.Clan, Modifier.weight(1f))
                PxButton("Görevlere Dön", color = Px.Panel, height = 34.dp, size = 13.sp) { back() }
            }
            PT(if (playing) "Gördüğün Sahneye Dokun, Yeniden İzle" else "Sahneler Oyundayken İzlenir", 11.sp, Px.Sub)
            Spacer(Modifier.height(6.dp))
            LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                items(q.optJSONArray("list").objs()) { s ->
                    val seen = s.optBoolean("seen")
                    Row(Modifier.fillMaxWidth().padding(bottom = 5.dp).pxPanel(Px.PanelDark)
                        .then(if (seen && playing) Modifier.clickable { GameSession.cmdNoSave("scene", "do" to "watch", "name" to s.optString("id")); watch() } else Modifier)
                        .heightIn(min = 44.dp).padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        PT(if (seen) s.optString("title") else "Henüz Görülmedi", 14.sp, if (seen) Px.Text else Px.Sub, Modifier.weight(1f))
                        if (seen) Icon("play", 16.dp, Px.Name)
                    }
                }
            }
        }
    }
}

// =========================================================================== Derin Kök
/** Derin Kök: kat seçimi, odadan sonraki armağan ve iniş sonu aynı pencerededir; hangisi olduğunu süren iniş belirler */
@Composable
private fun DeepScreen(close: () -> Unit) {
    var tick by remember { mutableIntStateOf(0) }
    val d = remember(tick) { GameSession.ui("deep") }
    val run = d.optJSONObject("run")
    fun act(what: String, n: Int = 0, quiet: Boolean = false) {
        val r = GameSession.cmd("deep", "do" to what, "n" to n)
        if (!r.ok || !quiet) Toaster.show(r.msg, r.ok)
        if (r.ok) close() else tick++
    }
    if (run == null) { DeepDoor(d, close, { act("raid", quiet = true) }) { act("enter", it, true) }; return }
    val raid = run.optBoolean("raid")
    val offer = run.optJSONArray("offer").objs()
    val gifts = run.optJSONArray("gifts").objs()
    Dim {
        PxPanel(Modifier.width(620.dp), pad = 14.dp) {
            if (offer.isNotEmpty()) {
                PT("Kök Sana Bir Şey Veriyor", 24.sp, Px.Clan, Modifier.align(Alignment.CenterHorizontally), outline = true, fit = true)
                PT(if (raid) "Birini seç, Titan düşene kadar seninle kalır." else "Birini seç, kat bitene kadar seninle kalır.", 13.sp, Px.Sub, Modifier.align(Alignment.CenterHorizontally))
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    offer.forEachIndexed { i, g ->
                        Column(Modifier.weight(1f).height(150.dp).pxPanel(Px.PanelDark).clickable { act("gift", i) }.padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween) {
                            DeepRune(g.optInt("i"), 52.dp)
                            PT(g.optString("name"), 16.sp, Px.Orange, fit = true)
                            PT(g.optString("text"), 12.sp, Px.Text, maxLines = 3, align = androidx.compose.ui.text.style.TextAlign.Center)
                        }
                    }
                }
            } else {
                val won = run.optBoolean("won"); val floor = run.optInt("floor")
                PT(if (won && raid) "Kadim Titan Sustu" else if (won) "$floor. Kat Temizlendi" else "Kök Seni Geri Verdi", 28.sp, if (won) Px.Name else Px.Hard, Modifier.align(Alignment.CenterHorizontally), outline = true, fit = true)
                val s = run.optInt("time"); val minute = s / 60; val second = (s % 60).toString().padStart(2, '0')
                PT(if (raid) "Süre $minute:$second · Zafer ${d.optJSONObject("raid")?.optInt("wins") ?: 0}" else "Süre $minute:$second · En derin kat ${d.optInt("best")}", 13.sp, Px.Sub, Modifier.align(Alignment.CenterHorizontally))
                Spacer(Modifier.height(10.dp))
                val gain = run.optJSONArray("gain")
                if ((gain?.length() ?: 0) == 0) PT(if (raid) "Titan ayakta kaldı. İstediğin kadar yeniden deneyebilirsin, haftanın ödülü seni bekler." else "Bir odayı bile geçemedin. Kural ve armağanlara göre silahını değiştirmeyi dene.", 13.sp, Px.Text, maxLines = 2)
                for (k in 0 until (gain?.length() ?: 0)) PT(gain!!.getString(k), 16.sp, Px.Clan, Modifier.align(Alignment.CenterHorizontally))
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (won) {
                        PxButton("Yukarı Çık", Modifier.weight(1f), Px.Dark, icon = "exit") { act("leave") }
                        if (!raid) PxButton("${floor + 1}. Kata İn", Modifier.weight(1.3f), Px.Green, icon = "play") { act("next", quiet = true) }
                    } else if (!run.optBoolean("dead")) PxButton("Yukarı Çık", Modifier.fillMaxWidth(), Px.Green, icon = "exit") { act("leave") }
                    else PxButton("Ağacın Dibinde Uyan", Modifier.fillMaxWidth(), Px.Green, icon = "respawn") { GameSession.cmd("respawn"); close() }
                }
            }
            if (gifts.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    PT("Armağanların:", 12.sp, Px.Sub)
                    gifts.forEach { DeepRune(it.optInt("i"), 24.dp) }
                }
            }
        }
    }
}

/** İniş kapısı: haftanın kuralları ve kat seçimi */
@Composable
private fun DeepDoor(d: JSONObject, close: () -> Unit, raid: () -> Unit, enter: (Int) -> Unit) {
    val best = d.optInt("best")
    var floor by remember { mutableIntStateOf(best + 1) }
    PxDialog("Derin Kök", close, 700.dp) {
        PT("Ağacın kökleri dünyanın altında birleşir. Her kat üç oda ve bir patrondur; her odadan sonra kökten bir armağan seçersin.", 13.sp, Px.Sub, maxLines = 2)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1.2f).pxPanel(Px.PanelDark).padding(10.dp)) {
                PT("Bu Haftanın Kuralları", 15.sp, Px.Clan)
                for (r in d.optJSONArray("rules").objs()) {
                    Spacer(Modifier.height(6.dp))
                    PT(r.optString("name"), 15.sp, Px.Orange)
                    PT(r.optString("text"), 12.sp, Px.Text, maxLines = 2)
                }
                Spacer(Modifier.height(8.dp))
                PT("${d.optInt("days")} gün sonra değişir", 12.sp, Px.Sub)
            }
            Column(Modifier.weight(1f).pxPanel(Px.PanelDark).padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PxButton("−", Modifier.width(56.dp), Px.Dark, height = 52.dp, size = 22.sp, enabled = floor > 1) { floor-- }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        PT("$floor", 40.sp, Px.Name, outline = true, raw = true)
                        PT("Kat · Sv ${11 + floor * 9 / 4}", 12.sp, Px.Sub)
                    }
                    PxButton("+", Modifier.width(56.dp), Px.Dark, height = 52.dp, size = 22.sp, enabled = floor <= best) { floor++ }
                }
                Spacer(Modifier.height(6.dp))
                PT("Patron: ${d.optJSONArray("boss")?.optString(floor - 1).orEmpty()}", 13.sp, Px.Text)
                PT("En derin $best · Bu hafta ${d.optInt("week_best")}", 12.sp, Px.Sub)
                Spacer(Modifier.height(8.dp))
                PxButton("İn", Modifier.fillMaxWidth(), Px.Green, icon = "play", height = 52.dp, size = 18.sp) { enter(floor) }
            }
        }
        // hikâye bitince: haftalık Titan Baskını
        d.optJSONObject("raid")?.let { r ->
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().pxPanel(Px.PanelDark).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    PT("Titan Baskını", 15.sp, Px.Clan)
                    PT(when {
                        !r.optBoolean("open") -> "Hikâyeyi bitirince açılır."
                        r.optBoolean("done") -> "Bu haftanın ödülünü aldın. Yeniden inersen 300 altın kazanırsın."
                        else -> "Kamptaki bütün kahramanlar seninle iner. Haftada bir büyük ödül verir."
                    }, 12.sp, Px.Text, maxLines = 2)
                }
                Spacer(Modifier.width(10.dp))
                PxButton("Baskına Git", Modifier.width(170.dp), Px.Orange, icon = "play", height = 48.dp, enabled = r.optBoolean("open")) { raid() }
            }
        }
        if (d.optInt("runs") >= d.optInt("full")) PT("Bugün ${d.optInt("full")} kattan sonra kazanç yarıya iner.", 12.sp, Px.Sub)
    }
}

/** Armağanın rünü: ortak halka içinde armağana özgü piksel damar */
@Composable
private fun DeepRune(i: Int, size: androidx.compose.ui.unit.Dp) {
    val hue = listOf(0xFFFF8A5A, 0xFFFFD34A, 0xFFE0506A, 0xFFB8C0C8, 0xFF7AE08A, 0xFF7AD8F0, 0xFF9AB0FF, 0xFFFFA03A, 0xFFF0E070, 0xFFB070E0, 0xFF60C8B0, 0xFFD0E060, 0xFFFF6A8A)[i.coerceIn(0, 12)]
    Canvas(Modifier.size(size)) {
        val u = this.size.width / 13f
        fun dot(x: Int, y: Int, c: Color) = drawRect(c, Offset(x * u, y * u), Size(u + 0.5f, u + 0.5f))
        val c = Color(hue)
        for (y in 0..12) for (x in 0..12) {
            val r = (x - 6) * (x - 6) + (y - 6) * (y - 6)
            if (r in 30..41) dot(x, y, c.copy(alpha = 0.55f)) else if (r < 30) dot(x, y, Color(0xFF14120E))
        }
        // simetrik damar: her armağanda başka dallanır
        var x = 0
        for (y in 10 downTo 2) {
            dot(6 + x, y, c); dot(6 - x, y, c)
            if ((i * 37 + y * 11) % 3 != 0) x = (x + if ((i + y) % 2 == 0) 1 else -1).coerceIn(0, 4)
            if ((i * 13 + y * 7) % 4 == 0) dot(6, y, Color.White.copy(alpha = 0.8f))
        }
    }
}

// =========================================================================== sohbet
@Composable
fun ChatPanel(modifier: Modifier = Modifier, onClose: () -> Unit, onPlayer: ((uid: String, name: String) -> Unit)? = null, startTab: Int = 0) {
    var tab by remember { mutableIntStateOf(startTab) }
    var msg by remember { mutableStateOf("") }
    // oyuncu menüsü yoksa (lobi) adına dokununca doğrudan profil açılır
    var profileOf by remember { mutableStateOf<String?>(null) }
    val channels = listOf("global", "clan", "dm", "system")
    val lines = Online.chat.filter { it.channel == channels[tab] }
    val state = rememberLazyListState()
    LaunchedEffect(lines.size) { if (lines.isNotEmpty()) state.animateScrollToItem(lines.size - 1) }
    Column(modifier.pxPanel(Color(0x9C141310)).padding(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            listOf("Genel", "Klan", "Özel", "Sistem").forEachIndexed { i, n ->
                Box(Modifier.background(if (i == tab) Px.Panel else Px.PanelDark).clickable { tab = i }.padding(horizontal = 9.dp, vertical = 6.dp)) {
                    PT(if (i == 2 && !com.zenvex.online.game.I18n.turkish) "Özel Mesajlar" else n, 14.sp, if (i == tab) Px.Text else Px.Sub)
                }
            }
            Spacer(Modifier.weight(1f))
            Box(Modifier.size(9.dp).clip(CircleShape).background(if (Online.online.value) Px.Name else Px.Sub))
            Spacer(Modifier.width(8.dp))
            PxIcon("close", size = 34.dp) { onClose() }
        }
        Spacer(Modifier.height(8.dp))
        if (channels[tab] == "dm") { FriendsPanel(Modifier.weight(1f).fillMaxWidth()); return@Column }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state) {
            items(lines) { l ->
                val who = l.uid.takeIf { !l.mine && l.channel != "system" && it.isNotEmpty() }
                Row(Modifier.padding(vertical = 2.dp).then(if (who != null) Modifier.clickable {
                    if (onPlayer != null) onPlayer(who, l.name) else profileOf = l.name
                } else Modifier), verticalAlignment = Alignment.CenterVertically) {
                    // gönderenin resmi ve çerçevesi (animasyonlu); sistem satırlarında yok
                    if (l.channel != "system" && l.avatar >= 0) { ProfileAvatar(l.avatar, l.frame, 30.dp, account = if (l.mine) Account.id.value else l.uid.removePrefix("a").toLongOrNull() ?: -1); Spacer(Modifier.width(5.dp)) }
                    if (l.tag.isNotEmpty() && l.channel != "clan") PT("[${l.tag}] ", 13.sp, Px.Clan, raw = true)
                    PT(l.name + ": ", 13.sp, if (l.mine) Px.Name else if (l.channel == "system") Px.Orange else Color(0xFF8CC8FF), raw = l.channel != "system")
                    PT(l.text, 14.sp, maxLines = 6, outline = true, raw = l.channel != "system")   // oyuncunun yazdığı çevrilmez
                }
            }
        }
        val needClan = channels[tab] == "clan" && Account.clan.value == null
        if (tab != 3 && (Online.chatLocked() || needClan)) {
            Row(Modifier.fillMaxWidth().pxPanel(Px.PanelDark).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon("lock", 18.dp, Px.Sub)
                Spacer(Modifier.width(8.dp))
                PT(if (needClan) "Klan Sohbeti İçin Bir Klana Katıl" else "Sohbet ${Online.CHAT_LEVEL}. Seviyede Açılır", 14.sp, Px.Sub)
            }
        } else if (tab != 3) Row(verticalAlignment = Alignment.CenterVertically) {
            var wait by remember { mutableLongStateOf(0L) }
            LaunchedEffect(wait) { if (wait > 0) { delay(200); wait = Online.chatWait() } }
            fun go() {
                val err = Online.send(channels[tab], msg)
                if (err == null) { msg = ""; Tut.ping("chat") } else Toaster.show(err, false)
                wait = Online.chatWait()
            }
            Field(msg, { if (it.length <= 140) msg = it }, if (tab == 0) "Herkese Yaz…" else "Klanına Yaz…", Modifier.weight(1f)) { go() }
            Spacer(Modifier.width(8.dp))
            if (wait > 0) Box(Modifier.size(44.dp).pxPanel(Px.PanelDark), contentAlignment = Alignment.Center) { PT("${(wait + 999) / 1000}", 16.sp, Px.Sub) }
            else PxButton("", height = 44.dp, icon = "play", color = Px.Blue) { go() }
        }
    }
    profileOf?.let { PlayerProfileDialog(it) { profileOf = null } }
}


// =========================================================================== takas
/**
 * Takas: solda çanta (dokun → teklife ekle), sağda iki teklif. Tekil ekipman dayanıklılığıyla gider (çubuk görünür).
 * Güvenlik: karşı teklif değişince Onayla 3 sn kilitlenir; sen hazırken karşı taraf teklifini değiştirirse sunucu takası
 * bitirmez, ekranda uyarı çıkar (iptal edip yeniden başlat).
 */
@Composable
fun TradeScreen(close: () -> Unit) {
    val st = Online.trade.value
    var tick by remember { mutableIntStateOf(0) }
    val inv = remember(tick) { GameSession.ui("inventory") }
    val offer = remember { androidx.compose.runtime.mutableStateListOf<Online.TradeItem>() }
    var gold by remember { mutableStateOf("") }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(250) } }
    fun push() {
        val g = gold.toIntOrNull() ?: 0
        Online.setTradeItems(offer.toList() + if (g > 0) listOf(Online.TradeItem("coin", g)) else emptyList())
    }
    ScreenFrame("Takas", "trade", { Online.cancelTrade(); close() }) {
        // reddedildi, iptal edildi ya da hiç açılamadı: ekran kapanır (eskiden sonsuza dek beklemede kalıyordu)
        if (st == null) { LaunchedEffect(Unit) { close() }; return@ScreenFrame }
        if (st.done) { T("Takas tamamlandı!", 18.sp, Pal.Green, bold = true); LaunchedEffect(Unit) { delay(1200); close() }; return@ScreenFrame }
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // çanta
            Column(Modifier.weight(1f).fillMaxHeight().glass(20.dp).padding(10.dp)) {
                SectionTitle(if (st.myOk) "Teklifin kilitli" else "Çantan (eklemek için dokun)")
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(Modifier.verticalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val slots = inv.optJSONArray("slots")
                    for (i in 0 until (slots?.length() ?: 0)) {
                        val s = slots!!.optJSONObject(i) ?: continue
                        val id = s.optString("id")
                        if (id.startsWith("ev_")) continue  // hesaba bağlı etkinlik ödülleri takas edilemez
                        val have = s.optInt("count")
                        val single = s.has("dur")
                        val used = if (single) offer.count { it.slot == i } else offer.filter { it.id == id && it.slot < 0 }.sumOf { it.n }
                        ItemSlot(id, have - used, s.optInt("rarity"), 54.dp, dur = if (single) s.optInt("dur") else -1) {
                            if (st.myOk || have - used <= 0) return@ItemSlot
                            if (single) offer += Online.TradeItem(id, 1, i, s.optInt("dur_raw", 1000))
                            else {
                                val ix = offer.indexOfFirst { it.id == id && it.slot < 0 }
                                if (ix >= 0) offer[ix] = offer[ix].copy(n = offer[ix].n + 1) else offer += Online.TradeItem(id, 1)
                            }
                            push()
                        }
                    }
                }
            }
            // teklifler
            Column(Modifier.weight(1.2f).fillMaxHeight().glass(20.dp, Pal.Blue).padding(12.dp)) {
                SectionTitle("Senin teklifin" + if (st.myOk) " ✔" else "")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    if (offer.isEmpty()) T("Çantandan eşya ekle", 12.sp, Pal.Sub)
                    for (it in offer) ItemSlot(it.id, it.n, 0, 54.dp, dur = if (it.slot >= 0) it.dur / 10 else -1) { if (!st.myOk) { offer.remove(it); push() } }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon("coin", 22.dp, Pal.Gold); Spacer(Modifier.width(6.dp))
                    Field(gold, { v -> if (!st.myOk) { gold = v.filter { c -> c.isDigit() }.take(7); push() } }, "Altın", Modifier.width(140.dp))
                }
                Spacer(Modifier.height(10.dp))
                SectionTitle("${st.otherName} teklifi" + if (st.theirOk) " ✔" else "")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    if (st.theirs.isEmpty()) T(if (st.tid > 0L) "Henüz bir şey eklemedi" else if (st.asked) "Karşı tarafın kabul etmesi bekleniyor…" else "Takas açılıyor…", 12.sp, Pal.Sub)
                    for (it in st.theirs) ItemSlot(it.id, it.n, 0, 54.dp, dur = if (it.dur < 1000 && it.id != "coin") it.dur / 10 else -1)
                }
                if (st.changedAfterReady) {
                    Spacer(Modifier.height(6.dp))
                    T("Sen onayladıktan sonra karşı taraf teklifini değiştirdi. Bu takas tamamlanamaz: iptal edip yeniden başlat.", 12.sp, Pal.Red, bold = true)
                }
                Spacer(Modifier.weight(1f))
                // karşı teklif yeni değiştiyse onay 3 sn bekler (son anda değiştirilen teklifi fark etmeden onaylama)
                val wait = ((st.theirsAt + 3000 - now) / 1000 + 1).toInt().coerceAtLeast(0).let { if (st.theirsAt + 3000 <= now) 0 else it }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GButton("İptal", Modifier.weight(1f), Tone.Red, height = 44.dp) { Online.cancelTrade(); close() }
                    GButton(when { st.myOk -> "Hazırım ✔"; wait > 0 -> "Onayla ($wait)"; else -> "Onayla" }, Modifier.weight(1.4f),
                        if (st.myOk || wait > 0 || st.tid <= 0L) Tone.Dark else Tone.Green, height = 44.dp) {
                        if (st.tid > 0L && wait == 0 && !st.changedAfterReady) Online.setTradeReady(!st.myOk)
                    }
                }
                if (!st.changedAfterReady) T("İki taraf da onaylayınca eşyalar takas edilir. Ekipman dayanıklılığıyla gider. Onayından sonra karşı teklif değişirse takas tamamlanmaz.", 11.sp, Pal.Sub, maxLines = 3)
            }
        }
    }
}

/** Rehberdeki bir madde: numara, başlık, açıklama ve işaretlenecek denetimin merkezi/yarıçapı (ekran pikseli; yoksa işaret çizilmez) */
private class GuideItem(val title: String, val text: String, val cx: Float, val cy: Float, val r: Float)

/**
 * İlk girişte (ya da Ayarlar'dan) gösterilen kontrol rehberi: denetimlerin üstünde numaralı nabız halkaları, ortada her numarayı
 * anlatan iki sütunlu panel. HUD'un üstünde çizilir; dokununca ya da "Anladım" ile kapanır ve bir daha kendiliğinden açılmaz.
 */
@Composable
fun BoxScope.ControlsGuide() {
    // zaman okuması her karede yeniden kurar: GameView'ın yazdığı bayrak (HudLayout.guideWanted) böylece izlenir
    val t = rememberTime()
    val ctx = LocalContext.current
    if (!HudLayout.guideWanted) return
    val tg = HudLayout.guideTargets; val surf = HudLayout.guideSurface
    val bag = HudLayout.bagBtn; val row = HudLayout.pocketRow
    val items = remember(tg.contentHashCode(), bag.contentHashCode(), row.contentHashCode()) {
        // GameView yüzey pikselini gerçek ekran pikseline çevirmek için Canvas boyutu gerekir: oran çizimde uygulanır (surf)
        val l = ArrayList<GuideItem>()
        l += GuideItem("Hareket", "Parmağını kaydır; sonuna kadar itersen koşarsın.", tg[0], tg[1], tg[2])
        l += GuideItem("Saldırı", "Çemberi düşmana doğru çevir; o yöne vurursun.", tg[3], tg[4], tg[5])
        l += GuideItem("Takla", "Baktığın yöne yuvarlanırsın; o an hasar almazsın.", tg[6], tg[7], tg[8])
        l += GuideItem("Çanta", "Eşyaların, üretim ve silahların burada.", -1f, -1f, 0f)
        l += GuideItem("Cepler", "Hızlı kullanım: iksir ve yiyecek; dokununca kullanılır.", -1f, -1f, 0f)
        l += GuideItem("Can ve Seviye", "Kırmızı çubuk canın. Portrenin çevresindeki altın halka dolunca seviye atlarsın.", -1f, -1f, 0f)
        l += GuideItem("Harita", "Kırmızı noktalar zombi, turuncu ünlem görev; dokununca büyür.", tg[9], tg[10], tg[11])
        l
    }
    val done = {
        HudLayout.guideReplay = false
        Audio.play("click", 0.8f, bus = Audio.Bus.Ui)
        Settings.save(ctx, Settings.current.copy(controlsGuide = false))
    }
    Box(Modifier.fillMaxSize().background(Color(0xB0000000)).clickable(remember { MutableInteractionSource() }, null) { done() }) {
        Canvas(Modifier.fillMaxSize()) {
            val k = size.width / surf[0].coerceAtLeast(1f)
            fun badge(n: Int, c: Offset, r: Float) {
                val ph = (t * 1.1f) % 1f
                drawCircle(Color(0xFFFFD34A).copy(alpha = 0.9f * (1f - ph)), r * (0.9f + 0.4f * ph), c, style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx()))
                drawCircle(Color(0xFFFFD34A).copy(alpha = 0.85f), r, c, style = androidx.compose.ui.graphics.drawscope.Stroke(2.5f.dp.toPx()))
                drawCircle(Color(0xFF15140F), 12.dp.toPx(), c)
                drawCircle(Color(0xFFFFD34A), 10.dp.toPx(), c)
                drawContext.canvas.nativeCanvas.apply {
                    val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                        color = 0xFF15140F.toInt(); textSize = 14.dp.toPx(); textAlign = android.graphics.Paint.Align.CENTER; typeface = android.graphics.Typeface.DEFAULT_BOLD
                    }
                    drawText(n.toString(), c.x, c.y + 5.dp.toPx(), p)
                }
            }
            for ((i, it) in items.withIndex()) {
                val c = when (it.title) {
                    "Çanta" -> if (bag[2] > bag[0]) Offset((bag[0] + bag[2]) / 2, (bag[1] + bag[3]) / 2) else null
                    "Cepler" -> if (row[2] > row[0] && bag[0] > row[0]) Offset((row[0] + bag[0]) / 2, (row[1] + row[3]) / 2) else null
                    "Can ve Güç" -> Offset(150.dp.toPx(), 34.dp.toPx())
                    else -> if (it.cx >= 0f) Offset(it.cx * k, it.cy * k) else null
                } ?: continue
                val r = when (it.title) {
                    "Çanta" -> (bag[2] - bag[0]) / 2 + 3.dp.toPx()
                    "Cepler" -> (bag[0] - row[0]) / 2 + 2.dp.toPx()
                    "Can ve Güç" -> 26.dp.toPx()
                    else -> it.r * k + 3.dp.toPx()
                }
                badge(i + 1, c, r)
            }
        }
        Column(Modifier.align(Alignment.Center).widthIn(max = 640.dp).fillMaxWidth(0.66f).clip(RoundedCornerShape(10.dp)).background(Color(0xF0141310))
            .padding(horizontal = 16.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            PT("Kontroller", 17.sp, Color(0xFFFFD34A), outline = true)
            Spacer(Modifier.height(6.dp))
            val half = (items.size + 1) / 2
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                for (col in 0..1) Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    for (i in col * half until minOf(items.size, (col + 1) * half)) {
                        Row(verticalAlignment = Alignment.Top) {
                            Box(Modifier.size(22.dp).clip(CircleShape).background(Color(0xFFFFD34A)), contentAlignment = Alignment.Center) { PT("${i + 1}", 13.sp, Color(0xFF15140F)) }
                            Spacer(Modifier.width(8.dp))
                            Column {
                                PT(items[i].title, 14.sp, Color(0xFFFFE6A0))
                                PT(items[i].text, 12.sp, Color(0xFFEDE8DA), maxLines = 4)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            PxButton("Anladım", Modifier.widthIn(min = 140.dp), color = Px.Green, height = 34.dp, size = 14.sp) { done() }
        }
    }
}

/** Öğretici katmanı: adım okuma, ekran rect'i kaydı ve parlak çerçeve + zıplayan ok + açıklama kartı çizimi */
object Tut {
    /** Şu an etkin (kabul edilmiş, bitmemiş) rehber adımının kimliği; yoksa boş */
    fun step(): String {
        val a = GameSession.ui("quests").optJSONArray("story") ?: return ""
        for (i in 0 until a.length()) {
            val q = a.optJSONObject(i) ?: continue
            if (q.optBoolean("guide") && q.optBoolean("on") && !q.optBoolean("ready")) return q.optString("id")
        }
        return ""
    }

    /** Etkin üretim görevinin istediği eşya ve tezgâh tarifi mi (rehber önce; yoksa null) */
    fun craftWant(): Pair<String, Boolean>? {
        val a = GameSession.ui("quests").optJSONArray("story") ?: return null
        val qs = (0 until a.length()).mapNotNull { a.optJSONObject(it) }.filter { it.optBoolean("on") && !it.optBoolean("ready") && it.has("craft") }
        val q = qs.firstOrNull { it.optBoolean("guide") } ?: qs.firstOrNull() ?: return null
        return q.optString("craft") to q.optBoolean("bench")
    }

    /** Olayı oyuna bildirir (görev hedefi "Ping"); bilinmeyen ad Rust'ta yok sayılır */
    fun ping(name: String) { GameSession.cmdNoSave("story_ping", "name" to name) }
}

/**
 * Parlatılacak bir ekran bölgesi: [rect] kök koordinatında (boundsInRoot), [label] kısa yazı. [tap]: dokunulacak yer
 * (parmak ucu ortasına inen el); değilse eşyanın varacağı yer (ok).
 */
class TutTarget(val rect: Rect?, val label: String, val below: Boolean = false, val tap: Boolean = true)

/**
 * Bir bileşenin kök koordinatındaki dikdörtgenini [map] içine yazar. [map] durum haritası olmalı (mutableStateMapOf):
 * yeni sekme/tarif ilk kez yerleşince işaret hemen çizilsin (düz HashMap'te başka bir yere dokunana dek görünmüyordu).
 */
fun Modifier.tutRect(map: MutableMap<String, Rect>, key: String): Modifier = onGloballyPositioned {
    val b = it.boundsInRoot()
    if (map[key] != b) map[key] = b
}

/**
 * Hedeflerin çevresine nabız gibi atan altın çerçeve ve ok çizer; [text] varsa sol üstte açıklama kartı gösterir.
 * Ekranı kaplayan bir Box içinde, her şeyin üstünde çağrılır (dokunuşları yutmaz).
 */
@Composable
fun TutLayer(targets: List<TutTarget>, text: String?, cardStart: Int = 230, cardEnd: Int = 340) {
    if (targets.isEmpty() && text == null) return
    val t = rememberTime()
    var root by remember { mutableStateOf(Offset.Zero) }
    val dn = LocalDensity.current
    Box(Modifier.fillMaxSize().onGloballyPositioned { root = it.positionInRoot() }) {
        for (g in targets) {
            val r = g.rect ?: continue
            TutMark(r, root, g.label, g.below, g.tap, t, dn)
        }
        if (text != null) {
            Box(Modifier.align(Alignment.TopStart).padding(start = cardStart.dp, end = cardEnd.dp, top = 4.dp)
                .clip(RoundedCornerShape(6.dp)).background(Color(0xE8241E10))
                .border(1.5.dp, Color(0xFFFFD34A).copy(alpha = 0.7f + 0.3f * sin(t * 4f)), RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 3.dp)) {
                PT(text, 10.5.sp, Color(0xFFFFF0C0), maxLines = 3)
            }
        }
    }
}

@Composable
private fun TutMark(r: Rect, root: Offset, label: String, below: Boolean, tap: Boolean, t: Float, dn: androidx.compose.ui.unit.Density) {
    val pad = with(dn) { 3.dp.toPx() }
    val x = r.left - root.x - pad; val y = r.top - root.y - pad
    val w = r.width + pad * 2; val h = r.height + pad * 2
    val pulse = 0.5f + 0.5f * sin(t * 5f)
    val gold = Color(0xFFFFD34A)
    Box(Modifier.offset { androidx.compose.ui.unit.IntOffset(x.roundToInt(), y.roundToInt()) }
        .size(with(dn) { w.toDp() }, with(dn) { h.toDp() })) {
        Canvas(Modifier.fillMaxSize()) {
            val rr = CornerRadius(6.dp.toPx())
            // dış parıltı: üç halka, nabızla genişleyip sönen
            for (k in 3 downTo 1) {
                val g = k * 3.dp.toPx() * (0.7f + 0.6f * pulse)
                drawRoundRect(gold.copy(alpha = (0.16f - k * 0.035f) * (0.6f + 0.8f * pulse)), Offset(-g, -g), Size(size.width + g * 2, size.height + g * 2),
                    rr, Stroke(3.dp.toPx()))
            }
            drawRoundRect(Color(0xFFFFE08A).copy(alpha = 0.65f + 0.35f * pulse), Offset.Zero, size, rr, Stroke(2.5.dp.toPx()))
            drawRoundRect(gold.copy(alpha = 0.10f + 0.10f * pulse), Offset.Zero, size, rr)
        }
        if (tap) {
            // dokun eli: parmak ucu hedefin ortasına iner (tut_hand), etiket hedefin üstünde/altında
            TutTap(label, above = !below)
        } else {
            val bounce = ((1f + sin(t * 5f)) * 3).dp
            Column(Modifier.align(if (below) Alignment.BottomCenter else Alignment.TopCenter)
                .offset(y = if (below) 4.dp + bounce else (-4).dp - bounce).tutAnchor(0.5f, if (below) 0f else 1f),
                horizontalAlignment = Alignment.CenterHorizontally) {
                if (below) Arrow(true, pulse)
                if (label.isNotEmpty()) Box(Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0xE0101010)).border(1.dp, gold.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 9.dp, vertical = 2.dp)) { PT(label, 12.sp, Color(0xFFFFF0C0)) }
                if (!below) Arrow(false, pulse)
            }
        }
    }
}

@Composable
private fun Arrow(up: Boolean, pulse: Float) {
    Canvas(Modifier.size(18.dp, 14.dp)) {
        val p = Path().apply {
            if (up) { moveTo(size.width / 2, 0f); lineTo(0f, size.height); lineTo(size.width / 2, size.height * 0.6f); lineTo(size.width, size.height) }
            else { moveTo(size.width / 2, size.height); lineTo(0f, 0f); lineTo(size.width / 2, size.height * 0.4f); lineTo(size.width, 0f) }
            close()
        }
        drawPath(p, Color(0xFFFFD34A).copy(alpha = 0.75f + 0.25f * pulse))
        drawPath(p, Color(0xB015140F), style = Stroke(1.5f))
    }
}

/**
 * Öğretici konuşma balonu (V19): eskiden oyun tuvalinde çiziliyordu ve üstteki arayüz katmanlarının (kontrol rehberi,
 * pencereler) arkasında kalıyordu. Şimdi HUD'ın en üst katmanında: GameView metni ve konumu HudLayout'a yazar.
 */
@Composable
fun GuideBubble() {
    rememberTime() // her karede yeniden okunur (HudLayout değerleri Compose durumu değil)
    val msg = com.zenvex.online.game.HudLayout.tutMsg
    val a = com.zenvex.online.game.HudLayout.tutAlpha
    if (msg.isEmpty() || a <= 0.01f || com.zenvex.online.game.HudLayout.guideWanted) return   // kontrol rehberinin yazılarını örtmesin
    val diana = com.zenvex.online.game.HudLayout.tutDiana
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        // can çubuğunun altında
        val top = maxOf(maxHeight * com.zenvex.online.game.HudLayout.tutTop, 92.dp)
        androidx.compose.foundation.layout.Row(Modifier.align(Alignment.TopStart).padding(start = 16.dp, top = top + ((1f - a) * -10f).dp)
            .alpha(a), verticalAlignment = Alignment.Top) {
            if (diana) {
                Box(Modifier.size(58.dp, 64.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xD8141310)).border(1.5.dp, Color(0xFF6A5A3A), RoundedCornerShape(6.dp))) {
                    FaceImage("npc/commander_0", 24f, 17f, 42f, Modifier.fillMaxSize())
                }
                androidx.compose.foundation.layout.Spacer(Modifier.width(4.dp))
            }
            Column(Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xE6141310))
                .border(1.5.dp, Color(0xFF6A5A3A), RoundedCornerShape(8.dp)).padding(horizontal = 12.dp, vertical = 7.dp)) {
                PT(if (diana) "Komutan Diana" else "İlk Adımlar", 12.sp, Color(0xFFFFD34A))
                PT(msg, 13.sp, Color(0xFFF2EEE4), maxLines = 5)
            }
        }
    }
}

/** NPC portre görseli (atlas npc/<ad>) */
fun npcSprite(kind: Int) = when (kind) {
    1 -> "npc/merchant_0"; 2 -> "npc/quest_0"; 3 -> "npc/doctor_0"; 4 -> "npc/mechanic_0"; 5 -> "npc/trainer_0"; 7 -> "npc/wizard_0"; 8 -> "npc/commander_0"; 9 -> "npc/fisher"; else -> "npc/guard_0"
}

/** Oyun içinde NPC'ye dokununca: konuşma (Rust talk komutu). */
@Composable
fun NpcDialogScreen(kind: Int, close: () -> Unit, open: (String) -> Unit) {
    var data by remember { mutableStateOf(talk(kind, "")) }
    if (data == null) { LaunchedEffect(Unit) { close() }; return }
    NpcDialogView(data!!, onOption = { id ->
        // "bye" ve "ok" (kabul sonrası Yola Çık, teslim sonrası Tamam) konuşmayı kapatır
        if (id == "bye" || id == "ok") { close(); return@NpcDialogView }
        val next = talk(kind, id)
        if (next == null) { close(); return@NpcDialogView }
        val o = next.optString("open")
        if (o.isNotEmpty()) open(o) else data = next
    }, onClose = close)
}

private fun talk(kind: Int, opt: String): JSONObject? {
    val r = GameSession.cmd("talk", "npc" to kind, "opt" to opt)
    if (!r.ok) { Toaster.show(r.msg, false); return null }
    return runCatching { JSONObject(r.msg) }.getOrNull()
}

/**
 * Konuşma paneli: solda portre (nefes alır), ad plakası, daktilo gibi akan satırlar; dokununca sonraki satır,
 * son satırda seçenek tuşları.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NpcDialogView(d: JSONObject, onOption: (String) -> Unit, onClose: () -> Unit, instant: Boolean = false) {
    val lines = d.optJSONArray("lines") ?: JSONArray()
    val opts = d.optJSONArray("opts") ?: JSONArray()
    var line by remember(d) { mutableIntStateOf(0) }
    val text = if (lines.length() > 0) lines.optString(line.coerceAtMost(lines.length() - 1)) else ""
    var shown by remember(d, line) { mutableIntStateOf(if (instant) text.length else 0) }
    LaunchedEffect(d, line) {
        while (shown < text.length) {
            delay(18)
            shown++
            if (shown % 3 == 0) Audio.play("click", 0.18f, 1.6f + (shown % 5) * 0.05f, Audio.Bus.Ui)
        }
    }
    val last = line >= lines.length() - 1
    val t = rememberTime()
    val tap = remember { MutableInteractionSource() }
    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xA0000000))))
            .clickable(tap, null) {
                // dokun: yazıyı tamamla → sonraki satır → son satırda boşluğa dokunmak konuşmayı kapatır
                if (shown < text.length) shown = text.length
                else if (!last) line++
                else onClose()
            },
    ) {
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 24.dp, vertical = 14.dp), verticalAlignment = Alignment.Bottom) {
            // portre
            Box(Modifier.size(170.dp, 220.dp), contentAlignment = Alignment.BottomCenter) {
                SpriteImage(npcSprite(d.optInt("npc")), Modifier.fillMaxSize().offset(y = (sin(t * 2f) * 1.5f).dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                // ad plakası
                Row(Modifier.pxPanel(Color(0xF0302A1C)).padding(horizontal = 12.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    PT(d.optString("name"), 18.sp, Px.Clan)
                    Spacer(Modifier.width(8.dp))
                    PT(d.optString("role"), 13.sp, Px.Sub)
                }
                Spacer(Modifier.height(4.dp))
                Column(Modifier.fillMaxWidth().heightIn(min = 110.dp).pxPanel(Color(0xF0201F1C)).padding(14.dp)) {
                    PT(text.take(shown), 16.sp, Px.Text, maxLines = 5)
                    Spacer(Modifier.weight(1f, fill = false))
                    if (!last || shown < text.length) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            PT(if (lines.length() > 1) "${line + 1}/${lines.length()}  ▼" else "▼", 12.sp,
                                Px.Sub.copy(alpha = 0.6f + 0.4f * sin(t * 5f)))
                        }
                    }
                }
                AnimatedVisibility(last && shown >= text.length, enter = fadeIn() + slideInVertically { it / 2 }) {
                    // seçenekler sarılarak dizilir (konu menüsünde 6 tuşa kadar)
                    FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (i in 0 until opts.length()) {
                            val o = opts.getJSONObject(i)
                            val id = o.optString("id")
                            val col = when {
                                id == "accept" || id == "ok" -> Px.Green
                                id == "turnin" || id == "more" -> Color(0xFFB08A2A)
                                id == "bye" || id == "back" -> Px.Dark
                                id == "chat" || id.startsWith("t:") -> Color(0xFF4A4A40)
                                else -> Px.Blue
                            }
                            PxButton(o.optString("label"), height = 40.dp, size = 14.sp, color = col) { onOption(id) }
                        }
                    }
                }
            }
        }
        PxIcon("close", Modifier.align(Alignment.TopEnd).padding(14.dp), size = 40.dp) { onClose() }
    }
}


/**
 * Ölçüsü sıfır çapa: içerik yerleşimi hiç etkilemez (işaretlenen tuş genişlemez, yanındaki tuşlar kaymaz). (ax, ay):
 * içeriğin çapa noktasına oturan yeri (0..1; 0.5, 1 → alt orta).
 */
fun Modifier.tutAnchor(ax: Float, ay: Float): Modifier = layout { m, _ ->
    val p = m.measure(androidx.compose.ui.unit.Constraints())
    layout(0, 0) { p.place((-p.width * ax).toInt(), (-p.height * ay).toInt()) }
}

@Composable
private fun TutLabel(label: String) {
    Box(Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0xD8101010)).border(1.dp, Color(0x99FFD34A), RoundedCornerShape(10.dp))
        .padding(horizontal = 9.dp, vertical = 2.dp)) { PT(label, 12.sp, Color(0xFFFFF0C0)) }
}




/**
 * Dokun eli (Interface/tut_hand): parmak ucu hedefin ortasına iner, basıp kalkar; dokunuşta halka yayılır. Etiket
 * [above] ise hedefin üstünde, değilse altında. Yalnız dokunulacak tuşlarda (sürükleme hedeflerinde ok kalır).
 */
@Composable
fun BoxScope.TutTap(label: String, above: Boolean = true) {
    val t = rememberTime()
    val ph = (t * 1.25f) % 1f
    // 0..0.35 iniş, 0.35..0.5 basılı, sonra kalkış
    val press = when { ph < 0.35f -> ph / 0.35f; ph < 0.5f -> 1f; else -> (1f - (ph - 0.5f) / 0.5f).coerceAtLeast(0f) }
    if (ph in 0.35f..0.85f) {
        val r = (ph - 0.35f) / 0.5f
        androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
            drawCircle(Color(0xFFFFF0C0).copy(alpha = 0.7f * (1f - r)), radius = size.minDimension * (0.18f + 0.45f * r),
                style = androidx.compose.ui.graphics.drawscope.Stroke(2.5f * density))
        }
    }
    // parmak ucu (görselde yatay %36, en üst) hedefin tam ortasına; basışta el bir an küçülür, halka yayılır
    Box(Modifier.align(Alignment.Center).tutAnchor(0.36f, 0f)) {
        val k = 1f - 0.12f * press
        ArtImage("tut_hand", Modifier.size((23 * k).dp, (34 * k).dp))
    }
    if (above) Box(Modifier.align(Alignment.TopCenter).offset(y = (-6).dp).tutAnchor(0.5f, 1f)) { TutLabel(label) }
    else Box(Modifier.align(Alignment.BottomCenter).offset(y = 6.dp).tutAnchor(0.5f, 0f)) { TutLabel(label) }
}

/** Hedefin çevresinde sönerek genişleyen yumuşak halka (dokunulacak tuşu belli eder) */
@Composable
fun TutPulse(modifier: Modifier = Modifier) {
    val t = rememberTime()
    androidx.compose.foundation.Canvas(modifier) {
        for (k in 0..1) {
            val ph = (t * 1.1f + k * 0.5f) % 1f
            drawCircle(Color(0xFFFFE6A0).copy(alpha = 0.55f * (1f - ph)), radius = size.minDimension / 2 * (0.9f + 0.35f * ph),
                style = androidx.compose.ui.graphics.drawscope.Stroke(2.5f * density))
        }
    }
}

/** Geniş (çubuk biçimli) hedefin çevresinde nabız gibi atan çerçeve */
@Composable
fun TutPulseWide(modifier: Modifier = Modifier) {
    val t = rememberTime()
    androidx.compose.foundation.Canvas(modifier.fillMaxSize()) {
        for (k in 0..1) {
            val ph = (t * 1.1f + k * 0.5f) % 1f
            val g = 10.dp.toPx() * ph
            drawRoundRect(Color(0xFFFFE6A0).copy(alpha = 0.6f * (1f - ph)), androidx.compose.ui.geometry.Offset(-g, -g),
                androidx.compose.ui.geometry.Size(size.width + g * 2, size.height + g * 2), androidx.compose.ui.geometry.CornerRadius(8.dp.toPx()),
                androidx.compose.ui.graphics.drawscope.Stroke(2.5f * density))
        }
    }
}

/** Araç eşyasının çizimi */
fun vehicleFigure(id: String): String = if (id == "veh_car") "car" else "night_stalker"

/** Araç görüntüsü hazır olana dek yoklar (model yüklenip çizilene kadar) */
@Composable
fun rememberVehicleIcon(id: String): ImageBitmap? {
    val model = vehicleFigure(id)
    val img by produceState<ImageBitmap?>(Figures.vehiclePictureNow(model)?.asImageBitmap(), model) {
        var n = 0
        while (value == null && n++ < 100) {
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Figures.vehiclePicture(model) }?.asImageBitmap()
            if (value == null) delay(150)
        }
    }
    return img
}

/** Araç eşyası kutunun içinde: kendi görüntüsü (yoksa atlas simgesi) */
@Composable
fun VehicleImage(id: String, modifier: Modifier) {
    val img = rememberVehicleIcon(id)
    if (img == null) { SpriteImage("i/$id", modifier); return }
    Canvas(modifier) {
        val k = minOf(size.width / img.width, size.height / img.height)
        val dw = img.width * k; val dh = img.height * k
        drawImage(img, IntOffset.Zero, IntSize(img.width, img.height), IntOffset(((size.width - dw) / 2).toInt(), ((size.height - dh) / 2).toInt()),
            IntSize(dw.toInt(), dh.toInt()), filterQuality = FilterQuality.Medium)
    }
}

/** Motosiklet silueti (boş araç yuvası ve araç tuşu): iki teker, gövde, sele, gidon */
fun DrawScope.motoGlyph(color: Color, stroke: Float = size.minDimension * 0.07f) {
    val w = size.width; val h = size.height
    val r = w * 0.17f
    val back = Offset(w * 0.22f, h * 0.68f); val front = Offset(w * 0.78f, h * 0.68f)
    drawCircle(color, r, back, style = Stroke(stroke))
    drawCircle(color, r, front, style = Stroke(stroke))
    drawCircle(color, r * 0.25f, back); drawCircle(color, r * 0.25f, front)
    // gövde: arka teker → motor → ön çatal
    val engine = Offset(w * 0.47f, h * 0.62f)
    drawLine(color, back, engine, stroke, StrokeCap.Round)
    drawLine(color, engine, Offset(w * 0.66f, h * 0.38f), stroke, StrokeCap.Round)
    drawLine(color, Offset(w * 0.66f, h * 0.38f), front, stroke, StrokeCap.Round)
    // depo ve sele
    drawLine(color, Offset(w * 0.30f, h * 0.44f), Offset(w * 0.60f, h * 0.42f), stroke * 1.6f, StrokeCap.Round)
    drawRect(color, Offset(w * 0.40f, h * 0.55f), Size(w * 0.14f, h * 0.12f))
    // gidon
    drawLine(color, Offset(w * 0.66f, h * 0.38f), Offset(w * 0.72f, h * 0.24f), stroke, StrokeCap.Round)
    drawLine(color, Offset(w * 0.66f, h * 0.24f), Offset(w * 0.80f, h * 0.24f), stroke, StrokeCap.Round)
}

/**
 * V21: motor simgesi elle çizilmez; gerçek motor modelinin (Nightstalker) karartılmış hâlidir. [tint] durumu belirler:
 * soluk = boş/bekleme (koyu ve saydam), parlak = hazır (daha açık). Model henüz hazır değilse eski çizgi siluet gösterilir.
 */
@Composable
fun MotoIcon(size: Dp, tint: Color, modifier: Modifier = Modifier, id: String = "veh_moto") {
    val img = rememberVehicleIcon(id.ifEmpty { "veh_moto" })
    if (img == null) { Canvas(modifier.size(size)) { motoGlyph(tint) }; return }
    val k = if (tint.alpha > 0.75f) 0.42f else 0.16f
    val filter = remember(k) {
        androidx.compose.ui.graphics.ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix(floatArrayOf(
            k, 0f, 0f, 0f, 0f,
            0f, k, 0f, 0f, 0f,
            0f, 0f, k, 0f, 0f,
            0f, 0f, 0f, 1f, 0f)))
    }
    Canvas(modifier.size(size)) {
        val sc = minOf(this.size.width / img.width, this.size.height / img.height)
        val dw = img.width * sc; val dh = img.height * sc
        drawImage(img, IntOffset.Zero, IntSize(img.width, img.height), IntOffset(((this.size.width - dw) / 2).toInt(), ((this.size.height - dh) / 2).toInt()),
            IntSize(dw.toInt(), dh.toInt()), alpha = if (tint.alpha > 0.75f) 1f else 0.7f, colorFilter = filter, filterQuality = FilterQuality.Medium)
    }
}

/**
 * Çantanın sağındaki yuvarlak araç tuşu: basınca yuvadaki araç yanına gelir ve binersin; araçtayken basınca inersin.
 * Patladıysa kalan bekleme süresi, değilse aracın canı halkada görünür.
 */
@Composable
fun VehRideButton(size: Dp = 50.dp) {
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(500); tick++ } }
    val v = remember(tick) { GameSession.ui("vehicle") }
    val id = v.optString("id")
    if (id.isEmpty()) return
    val riding = v.optBoolean("riding")
    val cd = v.optInt("cd")
    val hp = v.optInt("hp", 100)
    var busy by remember { mutableStateOf(false) }
    val label = com.zenvex.online.game.I18n.t("Araç")
    Box(
        Modifier.size(size).clip(CircleShape)
            .background(if (riding) Color(0xE0305A2A) else Color(0xCC2A2620))
            .border(2.dp, if (riding) Px.GreenHi else Px.Clan, CircleShape)
            .semantics { contentDescription = label; role = Role.Button }
            .clickable {
                if (busy) return@clickable
                busy = true
                Audio.play("click", 0.6f, bus = Audio.Bus.Ui)
                val r = GameSession.cmd("veh_ride")
                if (r.msg.isNotEmpty()) Toaster.show(r.msg, r.ok)
                busy = false; tick++
            },
        contentAlignment = Alignment.Center,
    ) {
        // can halkası (yeşil → kırmızı)
        Canvas(Modifier.fillMaxSize().padding(3.dp)) {
            if (cd <= 0) drawArc(durColor(hp), -90f, 360f * hp / 100f, false, style = Stroke(3.dp.toPx()))
        }
        MotoIcon(size * 0.62f, if (cd > 0) Color(0x88FFFFFF) else Color(0xFFF0E6C8), id = id)
        if (cd > 0) PT("$cd", 14.sp, Color.White, outline = true)
    }
}

/** Çantada ceplerin altındaki araç yuvası: boşken motosiklet silueti; doluyken aracın görüntüsü, canı ve beklemesi */
@Composable
fun VehSlot(veh: JSONObject?, size: Dp, selected: Boolean, glow: Boolean, modifier: Modifier) {
    val item = veh?.takeIf { it.optString("id").isNotEmpty() }
    Box(contentAlignment = Alignment.Center) {
        PxSlot(item, size, selected, glow = glow, modifier = modifier)
        if (item == null) Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            MotoIcon(size * 0.62f, Color(0x55FFFFFF))
            PT("Araç", (size.value * 0.17f).sp, Color(0x80FFFFFF), Modifier.align(Alignment.BottomCenter).padding(bottom = 1.dp), outline = true)
        }
    }
}
