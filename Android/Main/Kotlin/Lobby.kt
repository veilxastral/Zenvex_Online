package com.zenvex.online.ui

import com.zenvex.online.game.quiet
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenvex.online.BuildConfig
import com.zenvex.online.game.Account
import com.zenvex.online.game.GameSession
import com.zenvex.online.game.Legal
import com.zenvex.online.game.Mode
import com.zenvex.online.game.Store
import com.zenvex.online.ui.Motion.windowIn
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject


fun fmt(n: Int): String = com.zenvex.online.game.I18n.num(n.toLong())

/** 6 039 464 biçimi */
/** 7 haneli gösterim: 1 → "0 000 001", yönetici 0 → "0 000 000"; hesap yoksa "—" */
fun fmtId(id: Long): String = if (id < 0) "—" else id.toString().padStart(7, '0').reversed().chunked(3).joinToString(" ").reversed()

/**
 * Lobi: kayan dünya haritası üstünde solda büyük karakter vitrini, sağda oyuncu kartı ve OYNA.
 * Envanter, üretim, görevler vb. oyunun içinde.
 */
@Composable
fun LobbyScreen(go: (Screen) -> Unit, epoch: Int, world: LiveWorld) {
    var tick by remember { mutableIntStateOf(0) }
    val prof = remember(epoch, tick) { GameSession.ui("profile") }
    // oyun tamamen çevrimiçi: hesapsız oynanmaz (misafir yok)
    var dialog by remember { mutableStateOf(if (!Account.loggedIn) "welcome" else "") }
    var devTaps by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { Account.servers(); if (Account.loggedIn) Account.refresh() }
    // oyundan atıldıysak (başka cihaz, bakım, yasak, bağlantı) nedeni göster
    val kicked = com.zenvex.online.game.Session.kicked.value
    LaunchedEffect(kicked) { if (kicked != null) { Toaster.show(kicked, false); com.zenvex.online.game.Session.kicked.value = null } }

    // tam ekran bölümler lobiden de açılır; geri tuşu en üsttekini kapatır
    var panel by remember { mutableStateOf("") }
    val shut: () -> Unit = { panel = ""; tick++ }
    androidx.compose.runtime.SideEffect { world.view?.covered = panel.isNotEmpty() }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { world.view?.covered = false } }
    androidx.activity.compose.BackHandler(panel.isNotEmpty() || dialog.isNotEmpty() && dialog != "welcome") { if (panel.isNotEmpty()) shut() else dialog = "" }
    val goal = remember(epoch, tick) { nextGoal() }

    Box(Modifier.fillMaxSize()) {
        // kampın canlı görüntüsü arkadadır (WorldHost); üst ve alt kenar okunurluk için kararır
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0xA6090807), 0.24f to Color.Transparent, 0.56f to Color.Transparent, 1f to Color(0xD9090807))))
        CodeLogo(58.dp, Modifier.align(Alignment.TopCenter).padding(top = 12.dp).enter(0f, -1f, 0))
        // ---- sol üst: profil → dokununca düzenleme
        val pp = if (Account.loggedIn) Account.profile.value else JSONObject().put("name", prof.optString("name")).put("level", prof.optInt("level", 1))
        ProfileBadge(pp, !Account.loggedIn, Modifier.align(Alignment.TopStart).padding(start = 14.dp, top = 12.dp).enter(-1f, 0f, 0)) {
            dialog = if (Account.loggedIn) "profile" else "welcome"
        }
        // ---- sağ üst: para ve ikincil işler
        Row(Modifier.align(Alignment.TopEnd).padding(end = 14.dp, top = 12.dp).enter(1f, 0f, 0), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Purse("coin", prof.optLong("gold"), Pal.Gold); Purse("gem", prof.optLong("gems"), Color(0xFF7FD8FF))
            if (Mode.online) PxIcon("trophy", size = 48.dp, tint = Px.Clan) { dialog = "top" }
            PxIcon("mail", size = 48.dp) { panel = "mail" }
            PxIcon("info", size = 48.dp) { dialog = "news" }
            PxIcon("gear", size = 48.dp) { go(Screen.Settings) }
        }
        // ---- sol alt: oyuncunun en sık açtıkları
        Row(Modifier.align(Alignment.BottomStart).padding(start = 16.dp, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Dock("profile", "Kahraman", 1) { panel = "hero" }
            Dock("bag", "Çanta", 2) { panel = "bag" }
            Dock("quest", "Görevler", 3) { panel = "quests" }
            Dock("magic", "Yetenekler", 4, badge = prof.optInt("points")) { panel = "skills" }
            Dock("pass", "Sezon", 5) { panel = "pass" }
            Dock("flame", "Kamp", 6) { dialog = "camp" }
        }
        // ---- sağ alt: sıradaki hedef ve OYNA
        Column(Modifier.align(Alignment.BottomEnd).padding(end = 18.dp, bottom = 16.dp).width(290.dp).enter(1f, 0f, 2), horizontalAlignment = Alignment.CenterHorizontally) {
            if (Mode.online) {
                val n = Account.online[GameSession.server.value.id] ?: 0
                PT(GameSession.server.value.title, 13.sp, Px.Name)
                if (n > 0) PT("$n çevrimiçi", 12.sp, Px.Sub)
            }
            goal?.let { (title, sub) ->
                PT(title, 17.sp, Px.Orange, outline = true, align = TextAlign.Center)
                if (sub.isNotEmpty()) PT(sub, 13.sp, Px.Text, align = TextAlign.Center, maxLines = 2)
                Spacer(Modifier.height(6.dp))
            }
            PlayButton { if (Account.loggedIn) go(Screen.Loading) else dialog = "welcome" }
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                PxBar(prof.optInt("xp") / prof.optInt("xp_next", 1).toFloat().coerceAtLeast(1f), Color(0xFFE8C840), Modifier.weight(1f), 9.dp)
                if (prof.optInt("master") > 0) PT("Usta ${prof.optInt("master")}", 11.sp, Px.Clan, Modifier.padding(start = 8.dp))
                // sürüm: 7 dokunuş yönetici panelini açar
                PT(appVersion(), 11.sp, Px.Sub, Modifier.padding(start = 8.dp).clickable(remember { MutableInteractionSource() }, null) {
                    if (Mode.online) devTaps++
                    if (devTaps >= 7) { devTaps = 0; dialog = "dev" } else if (devTaps >= 4) Toaster.show("Yönetici paneline ${7 - devTaps} dokunuş")
                })
            }
        }

        if (panel.isNotEmpty()) {
            Box(Modifier.fillMaxSize().background(Color(0xFF15140F)).clickable(remember { MutableInteractionSource() }, null) {})
            when (panel) {
                "hero" -> CharactersScreen(shut); "bag" -> InventoryScreen(shut); "quests" -> QuestsScreen(shut)
                "skills" -> TreeScreen(shut); "pass" -> PassScreen(shut); "mail" -> MailScreen(shut)
            }
        }
        when (dialog) {
            "welcome" -> if (Mode.online) AccountDialog(first = true) { dialog = if (Account.loggedIn) "" else "welcome"; tick++ }
                else NameDialog { dialog = ""; tick++ }
            "top" -> TopDialog { dialog = "" }
            "news" -> NewsDialog { dialog = "" }
            "camp" -> CampScreen { dialog = ""; tick++ }
            "dev" -> DevMenu(onClose = { dialog = ""; tick++ })
            "profile" -> ProfileEditor({ dialog = "" }) { dialog = "rename" }
            "rename" -> RenameDialog { dialog = "profile" }
        }
    }
}


/** Lobideki hedef: etkin ana görevin adı ve yapılacak iş */
private fun nextGoal(): Pair<String, String>? {
    val list = GameSession.ui("quests").optJSONArray("story").objs()
    val q = list.firstOrNull { it.optBoolean("on") } ?: list.firstOrNull() ?: return null
    val n = if (q.optInt("goal") > 1) " (${q.optInt("n")}/${q.optInt("goal")})" else ""
    return q.optString("title") to (q.optString("hint").take(90) + n)
}

/** Lobi parçaları kenarlarından süzülerek gelir; [order] sırayla başlatır */
@Composable
private fun Modifier.enter(fromX: Float, fromY: Float, order: Int): Modifier {
    val far = if (com.zenvex.online.game.Settings.current.reduceMotion) 0f else 56f
    val k = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(60L * order); k.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 1f, stiffness = 260f)) }
    return graphicsLayer { val d = (1f - k.value) * far.dp.toPx(); translationX = d * fromX; translationY = d * fromY; alpha = k.value.coerceIn(0f, 1f) }
}

@Composable
private fun Purse(icon: String, amount: Long, tint: Color) {
    Row(Modifier.height(34.dp).background(Color(0xB3100F0D), RoundedCornerShape(17.dp)).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, 20.dp, tint); PT(" " + com.zenvex.online.game.I18n.num(amount), 15.sp)
    }
}

/** Alt sıradaki düğme: simge ve altında adı; basınca anında küçülür */
@Composable
private fun Dock(icon: String, label: String, order: Int, badge: Int = 0, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val down by src.collectIsPressedAsState()
    val k by androidx.compose.animation.core.animateFloatAsState(if (down) 0.93f else 1f, androidx.compose.animation.core.spring(0.8f, 1200f), label = "dock")
    Box(Modifier.enter(0f, 1f, order).graphicsLayer { scaleX = k; scaleY = k }.clickable(src, null) {
        com.zenvex.online.game.Audio.play("click", 0.6f, bus = com.zenvex.online.game.Audio.Bus.Ui); onClick() }) {
        Column(Modifier.width(76.dp).background(Color(0xCC1B1916), RoundedCornerShape(6.dp)).border(1.dp, Color(0x40FFE2B0), RoundedCornerShape(6.dp)).padding(vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, 40.dp)
            Spacer(Modifier.height(3.dp))
            PT(label, 12.sp, fit = true)
        }
        if (badge > 0) Box(Modifier.align(Alignment.TopEnd).size(20.dp).background(Px.Red, CircleShape), contentAlignment = Alignment.Center) { PT("$badge", 11.sp, Color.White) }
    }
}

/** OYNA: ekranın tek parlak işi; üstünden yavaşça ışık geçer */
@Composable
private fun PlayButton(onClick: () -> Unit) {
    val t = rememberTime()
    Box {
        PxButton("OYNA", Modifier.fillMaxWidth(), Px.Green, icon = "play", size = 32.sp, height = 70.dp, onClick = onClick)
        Canvas(Modifier.matchParentSize()) {
            val p = (t * 0.28f) % 1f * 2.2f - 0.6f
            drawRect(Brush.linearGradient(listOf(Color.Transparent, Color(0x33FFFFFF), Color.Transparent), Offset(size.width * p, 0f), Offset(size.width * (p + 0.22f), size.height)))
        }
    }
}

/**
 * Lobi ile oyunun paylaştığı dünya görüntüsü. Uygulama açıkken bir kez kurulur: OYNA'ya basınca yeniden yüklenmez, kamera ateşin başından
 * oyuncuya süzülür.
 */
class LiveWorld {
    var view by mutableStateOf<com.zenvex.online.game.GameView?>(null)
    val events = com.zenvex.online.game.GameEvents()
}

@Composable
fun WorldHost(world: LiveWorld, screen: Screen) {
    val ctx = LocalContext.current
    LaunchedEffect(screen == Screen.Splash) {
        if (screen == Screen.Splash || world.view != null) return@LaunchedEffect
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            GameSession.awaitTextures()
            for (g in listOf("world", "npcs")) quiet { com.zenvex.online.game.Atlas.get(ctx).preload(g) }
        }
        world.view = com.zenvex.online.game.GameView(ctx, world.events).apply { stage = true }
    }
    val v = world.view
    if (v != null) {
        androidx.compose.runtime.SideEffect {
            v.stage = screen != Screen.Game
            if (screen == Screen.Settings) v.covered = true else if (screen != Screen.Lobby) v.covered = false
        }
        androidx.compose.ui.viewinterop.AndroidView({ v }, Modifier.fillMaxSize())
    }
    androidx.compose.animation.AnimatedVisibility(v == null || !v.drawn.value, enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(0)),
        exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(700))) { Box(Modifier.fillMaxSize().background(Pal.Bg)) }
}

@Composable
internal fun HeroSprite(sel: Int, dir: Int, t: Float, unlocked: Boolean, actor: String = "lobby", weapon: String = "", skin: String = "") {
    Box(Modifier.fillMaxSize()) {
        HeroView(actor, sel, dir, t, unlocked, weapon, Modifier.fillMaxSize().padding(bottom = 26.dp), skin = skin)
        if (!unlocked) Icon("lock", 44.dp, Color.White.copy(alpha = 0.85f), Modifier.align(Alignment.Center))
    }
}

@Composable
private fun AccountCard(modifier: Modifier, onClick: () -> Unit) {
    Row(modifier.pxPanel(Color(0xE01E1D19)).clickable { onClick() }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(Color(0xFF5A3A2A)), contentAlignment = Alignment.Center) {
            Icon("user", 28.dp, Color(0xFFE8D8C8))
        }
        Spacer(Modifier.width(8.dp))
        Column {
            if (Account.loggedIn) {
                PT("ID: ${fmtId(Account.id.value)}", 15.sp)
                PT(Account.status.value.ifEmpty { "Çevrimiçi" }, 12.sp, if (Account.status.value == "Çevrimiçi") Px.Name else Px.Sub)
            } else {
                PT("Giriş Yapılmadı", 15.sp)
                PT("Oynamak için hesabına gir", 12.sp, Px.Clan)
            }
        }
    }
}

// =========================================================================== ad seçme (çevrimdışı ilk açılış)
/** Hesap yok: oyuncu yalnız adını seçer ve oyun başlar. Telefonda eski kayıt varsa adı hazır gelir. */
@Composable
fun NameDialog(done: () -> Unit) {
    val p = remember { GameSession.ui("profile") }
    var nick by remember { mutableStateOf(p.optString("name").takeIf { p.optInt("level", 1) > 1 }.orEmpty()) }
    var err by remember { mutableStateOf("") }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    fun go() {
        // klavye pencereyle birlikte kapansın: açık kalıp lobideki OYNA düğmesini örtüyordu
        focus.clearFocus(); keyboard?.hide()
        Account.register(nick) { e ->
            if (e != null) { err = e; return@register }
            GameSession.cmd("set_name", "name" to Account.name.value)
            done()
        }
    }
    Dim {
        PxPanel(Modifier.width(500.dp).verticalScroll(rememberScrollState()).clickable(remember { MutableInteractionSource() }, null) {}, pad = 18.dp) {
            PT("Adın Ne?", 26.sp, Px.Orange, outline = true)
            Spacer(Modifier.height(4.dp))
            PT("Kampta seni bu adla çağıracaklar. İnternet ve hesap gerekmez; ilerlemen bu telefonda saklanır.", 13.sp, Px.Sub, maxLines = 3)
            Spacer(Modifier.height(12.dp))
            // düğme alanın yanında: yatay ekranda klavye açılınca altta kalıp görünmüyordu
            Row(verticalAlignment = Alignment.CenterVertically) {
                Field(nick, { if (it.length <= 16) { nick = it; err = "" } }, "İsim (3-16)", Modifier.weight(1f)) { go() }
                Spacer(Modifier.width(10.dp))
                PxButton("Başla", Modifier.width(150.dp), Px.Green, icon = "play", size = 18.sp, height = 46.dp, enabled = nick.trim().length >= 3) { go() }
            }
            if (err.isNotEmpty()) { Spacer(Modifier.height(6.dp)); PT(err, 13.sp, Color(0xFFFF7A6A), maxLines = 2) }
        }
    }
}

// =========================================================================== hesap diyaloğu
/** Hesap aç / giriş yap. [first]: hesap yokken açılır ve hesap olmadan kapanmaz (oyun tamamen çevrimiçi). */
@Composable
fun AccountDialog(first: Boolean = false, close: () -> Unit) {
    var mode by remember { mutableIntStateOf(0) } // 0 yeni hesap, 1 giriş
    var nick by remember { mutableStateOf(GameSession.ui("profile").optString("name")) }
    var idText by remember { mutableStateOf("") }
    var keyText by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf("") }
    var newKey by remember { mutableStateOf("") }
    // Kullanım Şartları onayı: hesap açmadan ya da ID ile girmeden önce zorunlu
    var terms by remember { mutableStateOf(false) }
    val needTerms = { if (!terms) err = "Devam etmek için Kullanım Şartları'nı onayla"; terms }
    val ctx = LocalContext.current
    // düğmeye basınca klavye kapanır: açık kalıp hesap anahtarını ve Kopyala / Tamam düğmelerini örtüyordu
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    LaunchedEffect(busy, newKey) { if (busy || newKey.isNotEmpty()) { focus.clearFocus(); keyboard?.hide() } }
    Dim {
        PxPanel(Modifier.width(620.dp).verticalScroll(rememberScrollState()).clickable(remember { MutableInteractionSource() }, null) {}, pad = 14.dp) {
            if (newKey.isNotEmpty()) {
                PT("Hesabın hazır!", 22.sp, Px.Name)
                Spacer(Modifier.height(6.dp))
                PT("Zenvex ID: ${fmtId(Account.id.value)}", 18.sp)
                PT("Hesap anahtarı: $newKey", 18.sp, Px.Clan)
                Spacer(Modifier.height(6.dp))
                PT("Bu ikisini bir yere not et. Telefon değişirse bunlarla girersin.", 13.sp, Px.Sub, maxLines = 3)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PxButton("Kopyala", Modifier.weight(1f), Px.Dark) {
                        copy(ctx, "Zenvex ID: ${Account.id.value}  Anahtar: $newKey"); Toaster.show("Kopyalandı")
                    }
                    PxButton("Tamam", Modifier.weight(1f)) { close() }
                }
                return@PxPanel
            }
            // V19: yatay telefonda (360 dp yükseklik) tek sütun sığmıyordu, Giriş Yap ve Kapat ekranın altına kayıyordu:
            // iki sütun — solda sekmeler ve bilgi; sağda alanlar ve düğme
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(Modifier.weight(1f)) {
                    PxTabs(listOf("Yeni hesap", "Giriş yap"), mode) { mode = it; err = "" }
                    Spacer(Modifier.height(8.dp))
                    PT(if (first) "Zenvex tamamen çevrimiçi bir oyundur: ilerlemen sunucuda saklanır, her telefondan devam edersin."
                        else if (mode == 0) "Yeni hesap açınca sana bir Zenvex ID ve anahtar verilir; telefon değişirse onlarla girersin."
                        else "Başka telefonda açtığın hesaba ID ve anahtarla gir.", 12.sp, Px.Sub, maxLines = 4)
                    Spacer(Modifier.height(4.dp))
                    AccountTerms(terms) { terms = it; if (it) err = "" }
                    if (!first) {
                        Spacer(Modifier.height(8.dp))
                        PxButton("Kapat", Modifier.fillMaxWidth(), Px.Dark, size = 14.sp, height = 36.dp) { close() }
                    }
                }
                Column(Modifier.weight(1f)) {
                    if (mode == 0) {
                        PT("Oyuncu adın", 13.sp, Px.Sub)
                        Field(nick, { if (it.length <= 16) nick = it }, "İsim (3-16)", Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))
                        PxButton(if (busy) "Bekle…" else "Hesap Aç", Modifier.fillMaxWidth(), enabled = !busy, height = 42.dp, size = 16.sp) {
                            if (!needTerms()) return@PxButton
                            busy = true; err = ""
                            Account.register(nick) { e ->
                                busy = false
                                if (e != null) err = e else {
                                    com.zenvex.online.game.Legal.acceptTerms()
                                    newKey = Account.key
                                    GameSession.prefs().edit().putBoolean("guest_ok", true).apply()
                                    GameSession.cmd("set_name", "name" to Account.name.value)
                                    GameSession.save(cloud = true)
                                }
                            }
                        }
                    } else {
                        PT("Zenvex ID", 13.sp, Px.Sub)
                        Field(idText, { idText = it.filter { c -> c.isDigit() }.take(12) }, "örn: 0000001", Modifier.fillMaxWidth())
                        Spacer(Modifier.height(4.dp))
                        PT("Hesap anahtarı", 13.sp, Px.Sub)
                        Field(keyText, { keyText = it.take(16) }, "12 harfli anahtar", Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))
                        PxButton(if (busy) "Bekle…" else "Giriş Yap", Modifier.fillMaxWidth(), enabled = !busy, height = 42.dp, size = 16.sp) {
                            val id = idText.toLongOrNull() ?: run { err = "ID'yi yaz"; return@PxButton }
                            if (!needTerms()) return@PxButton
                            busy = true; err = ""
                            Account.login(id, keyText) { e ->
                                if (e != null) { busy = false; err = e } else {
                                    com.zenvex.online.game.Legal.acceptTerms()
                                    GameSession.prefs().edit().putBoolean("guest_ok", true).apply()
                                    GameSession.reload { busy = false; Toaster.show("Hoş geldin ${Account.name.value}!"); close() }
                                }
                            }
                        }
                    }
                    if (err.isNotEmpty()) { Spacer(Modifier.height(6.dp)); PT(err, 13.sp, Color(0xFFFF7A6A), maxLines = 3) }
                }
            }
        }
    }
}

fun copy(ctx: Context, text: String) {
    (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)?.setPrimaryClip(ClipData.newPlainText("zenvex", text))
}

// =========================================================================== küçük pencereler
@Composable
fun PxDialog(title: String, close: () -> Unit, width: Dp = 480.dp, content: @Composable () -> Unit) {
    // pencere dışına dokunmak kapatmaz (yanlışlıkla kapanıyordu): yalnız X ya da geri tuşu
    Dim {
        // perçinli metal çerçeve: başlık, çerçevenin üstündeki plakanın içinde durur
        Box(Modifier.width(width).windowIn().metalFrame(px = 0.9.dp, name = "frame_panel", corner = 52, top = 58, bottom = 28)
            .clickable(remember { MutableInteractionSource() }, null) {}) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 56.dp).padding(top = 5.dp).height(24.dp), contentAlignment = Alignment.Center) {
                PT(title, 17.sp, Px.Orange, fit = true, align = TextAlign.Center)
            }
            Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 48.dp, bottom = 22.dp)) { content() }
            Box(Modifier.align(Alignment.TopEnd).padding(end = 5.dp, top = 9.dp)) { CloseButton(36.dp) { close() } }
        }
    }
}

@Composable
fun TopDialog(close: () -> Unit) = BoardDialog(close)

/** Ekranlarda görünen sürüm: "Beta 0.3.12" */
fun appVersion(): String = "Beta " + BuildConfig.VERSION_NAME.substringBefore("-")

/** Haberler: oyunun amacı, nasıl oynanır, ilerleme ve bu sürümdeki yenilikler. */
@Composable
fun NewsDialog(start: Int = 0, close: () -> Unit) {
    var tab by remember { mutableIntStateOf(start) }
    PxDialog("Bilgi Ve Haberler", close, 640.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Amaç", "Nasıl Oynanır", "İlerleme", "Yenilikler", "Kurallar").take(if (Mode.online) 5 else 4).forEachIndexed { i, n ->
                PxButton(n, color = if (i == tab) Px.Blue else Px.Dark, height = 36.dp, size = 13.sp) { tab = i }
            }
        }
        Spacer(Modifier.height(8.dp))
        // 360 dp yüksekliğindeki telefonda da pencere ekrana sığar (içerik kayar)
        Column(Modifier.height(220.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (tab == 4) PT("Zenvex Online'ı herkes için adil ve keyifli tutmak için bu kurallara uy. Kuralları çiğneyen hesaplara yöneticiler işlem uygular.", 13.sp, Px.Sub, maxLines = 3)
            for ((head, body) in if (tab == 4) RULES else if (Mode.online) NEWS[tab] else offlineNews(tab)) {
                PT(head, 16.sp, Px.Clan)
                PT(body, 14.sp, Px.Text, maxLines = 8)
            }
            if (tab == 3) PT(appVersion() + if (Mode.online) " · Bu bir Beta sürümüdür: hataları ayarlardan ya da sohbetten bildir." else " · Bu bir Beta sürümüdür.", 12.sp, Px.Sub, maxLines = 2)
        }
    }
}

/** Çevrimdışı sürümde bilgi penceresi: yalnız çevrimiçi olan başlıklar çıkar, tek oyunculu düzeni anlatan başlık eklenir */
private fun offlineNews(tab: Int): List<Pair<String, String>> {
    val hide = setOf("Klan", "Klan Görevleri", "Güvenli Takas")
    val l = NEWS[tab].filter { it.first !in hide }.map { (h, b) -> (if (h == "Birlikte Oyna") "Cepheye Çık" else h) to b }
    return if (tab != 3) l else listOf("Çevrimdışı Sürüm" to "Oyun artık internetsiz ve hesapsız oynanır. Sezonlar, etkinlikler, posta, araç siparişi ve devlet üsleri telefonunda çalışır; ilerlemen de telefonunda saklanır. Çevrimiçi dünya daha sonra açılacak.") + l
}

private val NEWS: List<List<Pair<String, String>>> = listOf(
    listOf(
        "Hayatta Kal" to "Salgından sonra şehir zombilerle doldu. Amacın kamptan başlayarak güçlenmek, malzeme toplamak, eşya üretmek ve haritanın tehlikeli bölgelerini adım adım geri almak.",
        "Güçlen" to "Zombileri öldür, görevleri bitir, seviye atla. Her seviye +5 Can verir, silahların ve yumruğun daha sert vurur; yetenek ağacındaki düğümleri elmasla açarak gücünü, canını ve becerilerini geliştir.",
        "Birlikte Oyna" to "Bir klana katıl ya da kendi klanını kur. Klanınla devlet üslerine baskın yap, üssü ele geçir ve klan deponu doldur.",
    ),
    listOf(
        "Hareket" to "Sol joystick ile yürü; joystick'i sonuna kadar itersen koşarsın.",
        "Saldırı" to "Sağ joystick ile saldır: elin boşsa yumruk, bıçak ya da katana takılıysa kılıç darbesi. Kısa basılı tutup bırakırsan ağır vuruş çıkar.",
        "Takla" to "Takla tuşu seni kısa süre hasardan korur ve kuşatmadan kurtarır. Bekleme süresine dikkat et.",
        "NPC'ler" to "Bir NPC'ye dokununca konuşursun. Görevci görev verir, tüccar alır satar, doktor iyileştirir, tamirci aracını onarır, barınaktaki eğitmen köpek satar ve eğitir.",
        "Güvenli Bölge" to "Kamp ve ışınlanma noktaları güvenli bölgedir: zombiler giremez, girerlerse yıldırım çarpar. Can azalınca buraya dön.",
        "Çanta Ve Cepler" to "Çantadan eşyalarını kuşanırsın. İlk dört cep oyunda hızlı kullanım tuşu olur; ilaç ve iksirleri buraya koy.",
    ),
    listOf(
        "Seviye Ve Yetenekler" to "XP ile seviye atlarsın; her seviye +5 Can verir, silahların ve yumruğun daha sert vurur. Yetenek ağacında hasar, can, hız ve takla dallarındaki düğümleri elmasla aç. Ağacı sıfırlarsan harcadığın elmas kredi olarak kalır.",
        "Eşya Üretimi" to "Ağaç, taş ve hurda topla; çalışma tezgâhında silah, ekipman, ilaç ve sandık üret.",
        "Köpek" to "Köpeğini barınaktaki eğitmenden alırsın. Köpeğin seninle savaşır, seviye atlar ve eğitmende geliştirilir.",
        "Devlet Üsleri" to "Haritada askerlerin koruduğu devlet üsleri var. Keşfettiğinde üssün vereceği ödülü ve kalan süreyi haritada görürsün. Klan olarak ele geçir, süre bitene kadar savun.",
        "Klan" to "Klan seviyesi arttıkça üye sınırı, güçlendirmeler ve klan ödülleri açılır. Ele geçirilen üsler klana dakikada XP kazandırır.",
    ),
    listOf(
        "Yeni Bir Başlangıç" to "Oyun artık otuz yıl önceki yangın gecesiyle açılır: yürümeyi, vurmayı ve yuvarlanmayı oynarken öğrenirsin.",
        "Yenilenen Orman" to "Başlangıç Ormanı baştan kuruldu: halka yol, akan nehir, dört köprü ve keşfedilecek yirmi iki köşe. Yorulma da kalktı, dilediğin kadar koş.",
        "Işık Ve Su" to "Büyük şelale, suya düşen ay, sis, gölgeler ve vuruş efektleri yenilendi. Telefonun ısınırsa efektler kendiliğinden hafifler.",
        "Baştan Sona Hikâye" to "Yedi perde, yedi büyük düşman ve iki son. Sahneler oyunun içinde oynar; biten sahneyi Hikâye Defteri'nden yeniden izlersin.",
        "Yaşayan Dünya" to "Gece, gündüz, ay, yağmur, sis ve dört mevsim gerçek saatle değişir. Sonbaharda yapraklar dökülür, kışın göller donar.",
        "Göl Kenarında Balık" to "Olta al, kıyıya geç ve 48 türü albümüne ekle. Bazı balıklar yalnız gece, yağmurda ya da tek mevsimde çıkar.",
        "Kampın Büyüyor" to "Kampını on kademe büyüt. Dört kahramanın kendi hikâyesi var; onlarla oynadıkça güçlenirler.",
        "Hikâyeden Sonra" to "Kat kat inen Derin Kök ve her hafta yenilenen Titan Baskını seni bekler.",
        "Görünüm Ve Rahatlık" to "Kaplamalar Kahraman ekranında açık fiyatla durur, önce üstünde denersin. Ayarlar'da yazı boyutu, gece aydınlığı ve parlama azaltma var.",
        "Her Ay Yeni Sezon" to "2027 boyunca her ayın ilk günü yeni bir sezon başlar: 30 kademelik bilet, sezona özel görev, karakter kaplaması ve araç boyası. Ay bitmeden ödüllerini al.",
        "Yılın Dört Etkinliği" to "Ocakta Üs Fırtınası, nisanda Sürü Lideri, temmuzda Titan Avı, ekimde Kan Ayı. Her biri 14 gün sürer; etkinlik ekranı sıradakine kalan süreyi gösterir.",
        "Klan Görevleri" to "Haftalık klan görevleri tamamlanınca klan XP'si, altın ve iksirler kendiliğinden klana eklenir.",
        "Her Şeyin Canı Var" to "Silah, alet, zırh, yüzük ve kolye kullandıkça yıpranır (çantalar kırılmaz): yuvanın altındaki çubuk kalan canı, eşyaya dokununca yüzdesi görünür. Kırık eşya onarılana dek işe yaramaz; tezgâhta ya da Tamirci Viktor'da onar.",
        "Araçların Canı" to "Araba 500, motosiklet 200 can. Sürerken araç hasarı üstlenir ve yavaşça aşınır; patlarsa araba 60, motosiklet 30 saniye sonra yeniden çağrılır.",
        "Güvenli Takas" to "Ekipman dayanıklılığıyla takas edilir; karşı teklif değişince onay 3 saniye bekler, onayından sonra teklif değişirse takas tamamlanmaz.",
    ),
)


/** İsim değiştirme (profil düzenleyiciden). */
@Composable
fun RenameDialog(close: () -> Unit) {
    var nick by remember { mutableStateOf(Account.name.value) }
    PxDialog("İsim Değiştir", close) {
        Field(nick, { if (it.length <= 16) nick = it }, "Yeni İsim (3-16)", Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        PxButton("Kaydet", Modifier.fillMaxWidth(), height = 44.dp) {
            Account.rename(nick) { e -> if (e != null) Toaster.show(e, false) else { Toaster.show("İsim Değişti"); Account.refresh(); close() } }
        }
    }
}

/**
 * Bakım ve yasak kapıları: uygulama açıkken dakikada bir sunucuya sorulur.
 * Bakım açıkken yönetici hesabı ve yönetici cihazı (yönetici hesabının girdiği telefon) dışında herkes bakım ekranında kalır.
 */
object Gate {
    val maintenance = androidx.compose.runtime.mutableStateOf<JSONObject?>(null)

    /** Sunucuya ulaşılamıyor: oyun tamamen çevrimiçi olduğu için hiçbir ekran açılmaz (bakım ekranı da atlanamaz). */
    val offline = androidx.compose.runtime.mutableStateOf(false)

    /** Üst üste kaç yoklama ulaşamadı: tek bir takılma ekranı kapatmasın diye ikincide "Bağlantı Yok" açılır */
    @Volatile var misses = 0
        private set

    /** Uygulama arka planda: orada istekler kısıtlanır, ulaşılamaması internet yok demek değildir */
    @Volatile private var background = false

    fun poll() {
        if (background || !com.zenvex.online.game.Mode.online) return
        Account.status { r ->
            r.onSuccess { m -> misses = 0; offline.value = false; maintenance.value = if (m.optBoolean("on")) m else null }
                .onFailure { e ->
                    if (!background && e.message.orEmpty().contains("ulaşılamadı")) { misses++; if (misses >= 2) offline.value = true }
                }
        }
    }

    fun onBackground() { background = true }

    /** Öne dönünce beklemeden yeniden sorulur */
    fun onForeground() { if (background) { background = false; misses = 0; poll() } }
}

@Composable
fun GateHost() {
    if (!com.zenvex.online.game.Mode.online) return   // bakım, yasak ve bağlantı ekranları yalnız çevrimiçi sürümde
    LaunchedEffect(Unit) { while (true) { Gate.poll(); delay(when { Gate.offline.value -> 6_000L; Gate.misses > 0 -> 4_000L; else -> 45_000L }) } }
    val ban = Account.banned.value
    val m = Gate.maintenance.value
    when {
        ban != null -> BanScreen(ban)
        Gate.offline.value -> NoConnectionScreen()
        m != null && !Account.admin.value && !Account.adminDevice.value -> MaintenanceScreen(MaintMsg.pick(m.optString("msg"), com.zenvex.online.game.I18n.lang))
    }
}

/**
 * Bakım mesajı çok dillidir: yönetici her dil için ayrı metin yazar, sunucuda {"tr": "...", "en": "..."} JSON'u olarak durur
 * (eski düz metin de çalışır). Oyuncu kendi dilini görür; yoksa İngilizce, o da yoksa Türkçe, o da yoksa ilk dolu metin.
 */
object MaintMsg {
    fun parse(raw: String): Map<String, String> {
        if (raw.isBlank()) return emptyMap()
        if (!raw.trimStart().startsWith("{")) return mapOf("tr" to raw)
        return runCatching {
            val o = JSONObject(raw)
            o.keys().asSequence().associateWith { o.optString(it) }.filterValues { it.isNotBlank() }
        }.getOrDefault(mapOf("tr" to raw))
    }

    fun pick(raw: String, lang: String): String {
        val m = parse(raw)
        return m[lang] ?: m["en"] ?: m["tr"] ?: m.values.firstOrNull() ?: ""
    }

    fun encode(m: Map<String, String>): String {
        val o = JSONObject()
        for ((k, v) in m) if (v.isNotBlank()) o.put(k, v.trim())
        return if (o.length() == 0) "" else o.toString()
    }
}

/** İnternet yok: oyun çevrimiçi olduğu için her şeyin üstünde kalır; bağlantı gelince kendiliğinden kapanır. */
@Composable
fun NoConnectionScreen() {
    val t = rememberTime()
    Box(Modifier.fillMaxSize().background(Color(0xFF0C0E16)).clickable(remember { MutableInteractionSource() }, null) {}) {
        LiveScene(SceneKind.LOBBY, dim = 0.45f)
        Column(Modifier.align(Alignment.Center).metalFrame().padding(horizontal = 30.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Icon("radio", 44.dp, Px.Orange.copy(alpha = 0.5f + 0.5f * kotlin.math.sin(t * 4f)))
            Spacer(Modifier.height(6.dp))
            PT("Bağlantı Yok", 32.sp, Px.Orange, outline = true)
            Spacer(Modifier.height(6.dp))
            PT("Zenvex Online tamamen çevrimiçi oynanır. İnternetini kontrol et; bağlantı gelince devam edeceksin.", 15.sp, Px.Text, maxLines = 3)
            Spacer(Modifier.height(14.dp))
            PxButton("Tekrar Dene", height = 46.dp, size = 17.sp, icon = "refresh") { Gate.poll() }
        }
    }
}

/** Bakım ekranı: gece şehri, dönen dişliler, kıvılcım saçan kaynakçı, yanıp sönen uyarı lambaları. */
@Composable
fun MaintenanceScreen(msg: String) {
    val t = rememberTime()
    Box(Modifier.fillMaxSize().background(Color(0xFF0C0E16)).clickable(remember { MutableInteractionSource() }, null) {}) {
        // gece şantiyesi görseli + kaynak kıvılcımı, yanıp sönen ikaz lambaları
        LiveScene(SceneKind.EMBER, dim = 0.15f)
        Canvas(Modifier.fillMaxSize()) { maintenanceFx(t) }
        Column(Modifier.align(Alignment.Center).padding(top = 40.dp).metalFrame().padding(horizontal = 30.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            PT("Bakım Çalışması", 34.sp, Px.Orange, outline = true)
            Spacer(Modifier.height(6.dp))
            PT(msg.ifEmpty { "Hayatta kalanlar için kampı güçlendiriyoruz. Birazdan geri döneceğiz!" }, 16.sp, Px.Text, maxLines = 3)
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PxButton("Tekrar Dene", height = 46.dp, size = 17.sp, icon = "refresh") { Gate.poll() }
            }
            Spacer(Modifier.height(6.dp))
            PT("Ekran her dakika kendiliğinden yenilenir.", 12.sp, Px.Sub)
        }
    }
}

/** Bakım görselinin üstüne canlılık: görsel koordinatlarında (478x267) kaynak ışığı, kıvılcımlar, ikaz lambaları. */
private fun DrawScope.maintenanceFx(t: Float) {
    val iw = 478f; val ih = 267f
    val k = maxOf(size.width / iw, size.height / ih) * 1.06f
    val ox = (size.width - iw * k) / 2; val oy = (size.height - ih * k) / 2
    fun p(x: Float, y: Float) = Offset(ox + x * k, oy + y * k)
    // kaynak: düzensiz titreyen mavi-beyaz ışık ve sıçrayan kıvılcımlar
    val fl = (0.55f + 0.45f * sin(t * 31f) * sin(t * 7.3f + 1f)).coerceIn(0f, 1f)
    val w = p(73f, 162f)
    drawCircle(Brush.radialGradient(listOf(Color(0xFFBFE8FF).copy(alpha = 0.55f * fl), Color.Transparent), w, 42f * k), 42f * k, w)
    for (n in 0 until 14) {
        val ph = (t * 1.7f + n * 0.37f) % 1f
        val a = (n * 2.39f) + (t * 0.2f)
        val d = ph * (18f + (n % 5) * 5f)
        val sp = p(73f + cos(a) * d, 162f + sin(a) * d * 0.6f + ph * ph * 22f)
        drawRect(Color(0xFFFFF2B0).copy(alpha = (1f - ph) * fl), sp, Size(k * 0.9f, k * 0.9f))
    }
    // ikaz lambaları (vinç ve bariyerler)
    // sağdaki tezgâhta ikinci kaynakçı (daha sönük)
    val fl2 = (0.5f + 0.5f * sin(t * 23f + 2f) * sin(t * 5.1f)).coerceIn(0f, 1f)
    val w2 = p(355f, 203f)
    drawCircle(Brush.radialGradient(listOf(Color(0xFF9FD8FF).copy(alpha = 0.4f * fl2), Color.Transparent), w2, 22f * k), 22f * k, w2)
    val lamps = listOf(361f to 7f, 431f to 90f, 150f to 128f, 418f to 203f, 434f to 221f, 470f to 221f,
        452f to 89f, 24f to 49f, 27f to 118f, 16f to 222f, 51f to 219f, 397f to 202f, 463f to 179f)
    for ((i, xy) in lamps.withIndex()) {
        val on = sin(t * 3.2f + i * 1.7f) > 0.2f
        if (!on) continue
        val c = p(xy.first, xy.second)
        val col = if (i < 6) Color(0xFFFF3A2A) else Color(0xFFFFB02A)
        drawCircle(Brush.radialGradient(listOf(col.copy(alpha = 0.6f), Color.Transparent), c, 9f * k), 9f * k, c)
    }
}

private fun DrawScope.gear(c: Offset, r: Float, deg: Float, col: Color) {
    rotate(deg, c) {
        val teeth = 10
        val p = Path()
        for (i in 0 until teeth * 2) {
            val a = i * PI.toFloat() / teeth
            val rr = if (i % 2 == 0) r else r * 0.82f
            val x = c.x + cos(a) * rr; val y = c.y + sin(a) * rr
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        p.close()
        drawPath(p, col)
        drawCircle(Color(0xFF0C0E16), r * 0.3f, c)
    }
}

/** Yasak ekranı: tarih ve neden. */
@Composable
fun BanScreen(info: String) {
    val parts = info.split("|")
    Box(Modifier.fillMaxSize().background(Color(0xF0100808)).clickable(remember { MutableInteractionSource() }, null) {}, contentAlignment = Alignment.Center) {
        Column(Modifier.width(520.dp).pxPanel(Color(0xF02A1414)).padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon("lock", 54.dp, Color(0xFFE05040))
            PT("Hesabın Askıya Alındı", 28.sp, Color(0xFFFF6A5A), outline = true)
            Spacer(Modifier.height(8.dp))
            PT("Bitiş: ${parts.getOrElse(0) { "" }}", 16.sp, Px.Text)
            if (parts.getOrElse(1) { "" }.isNotBlank()) PT("Neden: ${parts[1]}", 15.sp, Px.Sub, maxLines = 3)
            Spacer(Modifier.height(10.dp))
            PT("Hata olduğunu düşünüyorsan Ayarlar → Destek bölümünden bize yaz.", 12.sp, Px.Sub, maxLines = 2)
            Spacer(Modifier.height(10.dp))
            PxButton("Tekrar Dene", height = 44.dp, size = 16.sp, icon = "refresh") { Account.refresh() }
        }
    }
}

/** Ayarlar > Yasal'daki metinler (sıra ekrandaki sıradır) */
private val PAGE_ORDER = listOf("privacy", "terms", "presale", "sales", "content", "promo", "imprint")
/** düğmeye sığan kısa adlar */
private val SHORT = mapOf("privacy" to "KVKK Aydınlatma Metni", "content" to "İçerik ve Telif Bildirimi", "promo" to "Ticari İleti Onay Metni")

/**
 * Yasal pencereler (MainActivity kökünde, her ekranın üstünde):
 *  - ilk açılış aydınlatması (KVKK m.10) — onaylanmadan oyun ve cihaz kimliği gönderimi başlamaz,
 *  - güncellenen Kullanım Şartları'nın yeniden onayı,
 *  - satın alma öncesi bilgilendirme ve onay (6502 m.48, Mesafeli Sözleşmeler Yönetmeliği m.5 ve m.15/1-ğ),
 *  - tam ekran yasal metin okuyucu.
 */
@Composable
fun LegalHost() {
    // hesap değişince (giriş, kayıt, çıkış) onaylanan şartlar sürümü ve bildirim tercihi sunucudan alınır
    LaunchedEffect(Account.id.value) { if (Account.loggedIn) Legal.sync() else Legal.termsNeeded.value = false }
    when {
        !Legal.noticeSeen.value -> NoticeDialog()
        Legal.termsNeeded.value && Account.loggedIn -> TermsUpdateDialog()
    }
    Store.confirm.value?.let { PurchaseConfirm(it) }
    Legal.open.value?.let { id -> LegalReader(id) { Legal.open.value = null } }
}

// =========================================================================== küçük parçalar
@Composable
fun LegalCheck(checked: Boolean, text: String, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(22.dp).clip(RoundedCornerShape(3.dp)).background(if (checked) Px.Green else Color(0xFF17160F))
            .border(2.dp, if (checked) Px.GreenHi else Px.Sub, RoundedCornerShape(3.dp)), contentAlignment = Alignment.Center) {
            if (checked) Icon("check", 16.dp, Color.White)
        }
        Spacer(Modifier.width(8.dp))
        PT(text, 12.sp, Px.Text, Modifier.weight(1f), maxLines = 8)
    }
}

/** Metne bağlantı: dokununca tam ekran okuyucuda açılır */
@Composable
fun LegalLink(id: String, label: String? = null) {
    val title = label ?: Legal.page(id)?.title ?: id
    PT(title, 12.sp, Color(0xFF8CC2FF), Modifier.clip(RoundedCornerShape(3.dp)).clickable { Legal.open.value = id }.padding(horizontal = 4.dp, vertical = 9.dp), maxLines = 2)
}

@Composable
private fun LegalPara(raw: String, dark: Boolean = false) {
    val text = if (dark) Color(0xFF2B2A24) else Px.Text
    // pencere metinleri ve ilk açılış bilgilendirmesi çevrilir (madde işareti ayrı); okuyucudaki yasal sayfalar ([dark])
    // olduğu gibi Türkçe kalır: bağlayıcı dil Türkçedir
    val tr = if (dark) raw else com.zenvex.online.game.I18n.t(raw)
    val p = when {
        !raw.startsWith("- ") -> tr
        dark -> raw
        tr != raw -> if (tr.startsWith("- ")) tr else "- $tr"
        else -> "- " + com.zenvex.online.game.I18n.t(raw.removePrefix("- "))
    }
    when {
        Regex("^\\d+\\.\\s").containsMatchIn(p) && p.length < 60 ->
            PT(p, 15.sp, if (dark) Color(0xFF6A4A1A) else Px.Clan, Modifier.padding(top = 10.dp, bottom = 4.dp), maxLines = 2, raw = true)
        p.startsWith("- ") -> Row(Modifier.padding(start = 6.dp, bottom = 4.dp)) {
            PT("•", 13.sp, text)
            Spacer(Modifier.width(6.dp))
            PT(p.removePrefix("- "), 13.sp, text, Modifier.weight(1f), maxLines = 40, raw = true)
        }
        else -> PT(p, 13.sp, text, Modifier.padding(bottom = 8.dp), maxLines = 60, raw = true)
    }
}

/** Tam ekran yasal metin okuyucu: başlıklar ve maddeler biçimli, kaydırılır; herkese açık bağlantı paylaşılabilir. */
@Composable
fun LegalReader(id: String, close: () -> Unit) {
    val ctx = LocalContext.current
    val page = Legal.page(id) ?: run { close(); return }
    Dim {
        Column(Modifier.fillMaxWidth(0.88f).fillMaxHeight(0.94f).clip(RoundedCornerShape(10.dp)).background(Color(0xF7F4EFE2))
            .border(2.dp, Color(0xFF8A7A5A), RoundedCornerShape(10.dp)).clickable(remember { MutableInteractionSource() }, null) {}) {
            Row(Modifier.fillMaxWidth().background(Color(0xFF2B2A24)).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon("shield", 20.dp, Px.Clan)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    PT("Zenvex Online · Metin Sürümü ${Legal.version}", 11.sp, Px.Sub, maxLines = 2)
                    PT(page.title, 16.sp, Px.Text, maxLines = 2)
                }
                PxButton("Bağlantıyı Paylaş", height = 32.dp, size = 12.sp, color = Px.Dark, icon = "globe") {
                    quiet {
                        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, Legal.url(id)), null))
                    }
                }
                Spacer(Modifier.width(6.dp))
                PxButton("Kapat", height = 32.dp, size = 12.sp, color = Px.Red) { close() }
            }
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 14.dp)) {
                if (com.zenvex.online.game.I18n.lang != "tr") PT("Bu metnin bağlayıcı dili Türkçedir.", 12.sp, Color(0xFF6A4A1A), Modifier.padding(bottom = 8.dp), maxLines = 2)
                for (p in page.paras) LegalPara(p, dark = true)
            }
        }
    }
}

@Composable
private fun LegalDialogFrame(title: String, icon: String = "shield", content: @Composable ColumnScope.() -> Unit) {
    Dim {
        PxPanel(Modifier.fillMaxWidth(0.84f).fillMaxHeight(0.92f).clickable(remember { MutableInteractionSource() }, null) {}, pad = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, 22.dp, Px.Clan)
                Spacer(Modifier.width(8.dp))
                PT(title, 17.sp, Px.Clan, maxLines = 2)
            }
            Spacer(Modifier.height(6.dp))
            content()
        }
    }
}

// =========================================================================== ilk açılış aydınlatması
@Composable
private fun NoticeDialog() {
    LegalDialogFrame("Kişisel Verilerinin İşlenmesi Hakkında Bilgilendirme") {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
            for (p in Legal.notice) LegalPara(p)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            LegalLink("privacy", "Aydınlatma Metninin Tamamı")
            LegalLink("terms")
            LegalLink("imprint")
        }
        Spacer(Modifier.height(4.dp))
        PxButton("Okudum, Anladım", Modifier.fillMaxWidth(), height = 40.dp, size = 15.sp, icon = "check") { Legal.ackNotice() }
    }
}

// =========================================================================== şartlar güncellendi
@Composable
internal fun TermsUpdateDialog() {
    var ok by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    LegalDialogFrame("Kullanım Şartları Güncellendi") {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
            LegalPara("Kullanım Şartları, Aydınlatma Metni ve satın alma metinlerimiz güncellendi (metin sürümü ${Legal.version}). Oyuna devam etmeden önce güncel Kullanım Şartları'nı okuyup onaylaman gerekiyor.")
            LegalPara("Kabul etmezsen hesabından çıkış yapılır; hesabın ve ilerlemen silinmez. Hesabının silinmesini istersen Ayarlar > Yasal ekranını kullanabilirsin.")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { LegalLink("terms"); LegalLink("privacy"); LegalLink("presale") }
            LegalCheck(ok, "Kullanım Şartları'nı okudum ve kabul ediyorum.") { ok = it }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PxButton("Kabul Etmiyorum, Çıkış Yap", Modifier.weight(1f), color = Px.Dark, height = 40.dp, size = 13.sp) {
                GameSession.save(cloud = true); com.zenvex.online.game.Session.end(); Account.logout()
                Legal.termsNeeded.value = false
                GameSession.reload { Toaster.show("Hesaptan Çıkıldı") }
            }
            PxButton(if (busy) "Bekle…" else "Onayla ve Devam Et", Modifier.weight(1f), enabled = ok && !busy, height = 40.dp, size = 14.sp) {
                busy = true
                Legal.acceptTerms { e -> busy = false; if (e != null) Toaster.show(e, false) }
            }
        }
    }
}

// =========================================================================== satın alma öncesi bilgilendirme
@Composable
private fun PurchaseConfirm(id: String) {
    val p = Store.product(id) ?: JSONObject().put("id", id).put("title", id)
    val meta = p.optJSONObject("meta") ?: JSONObject()
    val kind = p.optString("kind")
    val price = Store.price(p.optDouble("price"))
    var ok by remember(id) { mutableStateOf(false) }
    val close = { Store.confirm.value = null }
    LegalDialogFrame("Satın Alma Onayı", "crate") {
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            // sol: ürün, içerik, fiyat, teslim
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                PT(p.optString("title"), 20.sp, Px.Orange, maxLines = 2)
                Spacer(Modifier.height(4.dp))
                val lines = buildList {
                    val gems = p.optLong("gems")
                    if (gems > 0) add("$gems Elmas")
                    if (gems > 0 && kind == "gems" && p.optBoolean("first")) add("İlk alım: 2 katı, toplam ${gems * 2} Elmas")
                    if (p.optLong("gold") > 0) add("${p.optLong("gold")} Altın")
                    val items = p.optJSONArray("items")
                    if (items != null && items.length() > 0) add("${items.length()} çeşit eşya (aşağıda)")
                    when (kind) {
                        "card" -> {
                            val days = meta.optInt("days")
                            add("$days gün boyunca her gün ${meta.optInt("daily_gems")} Elmas + ${meta.optLong("daily_gold")} Altın")
                            if (meta.has("daily_items")) add("Her gün ayrıca 1 kahraman nişanı")
                            add("Günlük ödül Mağaza > Kartlar'dan alınır; alınmayan ödüller 3 güne kadar birikir. $days gün sonunda kart kendiliğinden biter.")
                        }
                        "pass" -> add("Geçerli sezonun bileti: oynadığın sunucudaki (${GameSession.server.value.title}) karakterinde açılır, sezon bitince sona erer.")
                        "pack" -> add("Seviye paketi: yalnız teklif süresi içinde ve bir kez alınabilir.")
                    }
                }
                for (l in lines) LegalPara("- $l")
                val items = p.optJSONArray("items")
                if (items != null && items.length() > 0) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (i in 0 until minOf(items.length(), 6)) {
                        val it = items.getJSONObject(i)
                        ItemSlot(it.optString("id"), it.optInt("n"), size = 40.dp)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PT("Toplam fiyat:", 14.sp, Px.Sub)
                    Spacer(Modifier.width(6.dp))
                    PT(price, 18.sp, Px.Clan)
                }
                PT("Vergiler dahildir. Ek masraf yoktur.", 11.sp, Px.Sub, maxLines = 3)
                Spacer(Modifier.height(4.dp))
                LegalPara("- Tek seferlik satın alma: abonelik değildir, otomatik yenilenmez, tekrar ücret alınmaz.")
                LegalPara("- Teslim: ödeme onaylanınca hemen; elmas, altın ve eşyalar postana, bilet karakterine, kart Mağaza > Kartlar'a.")
                LegalPara("- Kart bilgilerin bize ulaşmaz.")
                LegalPara("- Satıcı: ${Legal.operator["UNVAN"].orEmpty()}")
            }
            // sağ: cayma hakkı, metinler, onay
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(Color(0x334A2A20)).border(2.dp, Color(0xFFB0573F), RoundedCornerShape(4.dp))
                    .padding(8.dp)) {
                    PT("Cayma Hakkı Yoktur", 14.sp, Color(0xFFFF9A7A))
                    PT("Bu ürün onayından hemen sonra hesabına teslim edilen dijital içeriktir. Mesafeli Sözleşmeler Yönetmeliği m.15/1-ğ uyarınca cayma hakkı bulunmaz.",
                        12.sp, Px.Text, maxLines = 6)
                    PT("İçerik teslim edilmez ya da ayıplı olursa 6502 sayılı Kanun'daki hakların saklıdır (Ayarlar > Destek > Ödeme).", 12.sp, Px.Text, maxLines = 5)
                }
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { LegalLink("presale"); LegalLink("sales") }
                LegalCheck(ok, "Ön Bilgilendirme Formu'nu ve Mesafeli Satış Sözleşmesi'ni okudum, onaylıyorum. İçeriğin hemen teslim edilmesini ve bu nedenle cayma hakkımın olmadığını kabul ediyorum.") { ok = it }
                PT("18 yaşından küçüksen satın almadan önce velinden izin al.", 11.sp, Px.Sub, maxLines = 2)
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PxButton("Vazgeç", Modifier.weight(1f), color = Px.Dark, height = 40.dp, size = 14.sp) { close() }
            PxButton("Siparişi Onayla · Ödeme Yükümlülüğü Doğurur", Modifier.weight(1.6f), enabled = ok, height = 40.dp, size = 13.sp) { Store.launch() }
        }
    }
}

// =========================================================================== Ayarlar > Yasal
private val DATE = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.forLanguageTag("tr-TR"))

/** Yasal metinler, satın alma geçmişi, KVKK veri özeti, hesap silme talebi; iki sütun, kaydırma yok. */
@Composable
fun ColumnScope.LegalPanel() {
    var dialog by remember { mutableStateOf<String?>(null) }
    var deleteAt by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(Account.id.value) {
        if (Account.loggedIn) Account.consentState { r -> r.onSuccess { o -> deleteAt = if (o.isNull("delete_requested_at")) null else o.optLong("delete_requested_at") } }
    }
    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight()) {
            PT("Yasal Metinler", 14.sp, Px.Clan)
            Spacer(Modifier.height(4.dp))
            for (row in PAGE_ORDER.mapNotNull { Legal.page(it) }.chunked(2)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (pg in row) PxButton(SHORT[pg.id] ?: pg.title, Modifier.weight(1f), color = Px.Dark, height = 34.dp, size = 11.sp) { Legal.open.value = pg.id }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
                Spacer(Modifier.height(5.dp))
            }
            PT("Metin sürümü ${Legal.version} · Oyun ${appVersion()}", 11.sp, Px.Sub, maxLines = 2)
            PT("Yazı tipleri: Big Shoulders, Pixelify Sans (SIL Open Font License).", 10.sp, Px.Sub, maxLines = 2)
        }
        Column(Modifier.weight(1f).fillMaxHeight()) {
            PT("Hesabım ve Verilerim (KVKK m.11)", 14.sp, Px.Clan, maxLines = 2)
            Spacer(Modifier.height(4.dp))
            if (!Account.loggedIn) {
                PT("Satın alma geçmişi ve veri özeti için hesabına gir.", 12.sp, Px.Sub, maxLines = 3)
                return@Column
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PxButton("Satın Almalarım", Modifier.weight(1f), color = Px.Blue, height = 34.dp, size = 12.sp, icon = "crate") { dialog = "purchases" }
                PxButton("Verilerim", Modifier.weight(1f), color = Px.Blue, height = 34.dp, size = 12.sp, icon = "eye") { dialog = "data" }
            }
            Spacer(Modifier.height(5.dp))
            PT("Bilgi, düzeltme, silme ve itiraz başvuruları için Ayarlar > Destek ekranında \"KVKK\" konusunu seç; en geç 30 gün içinde ücretsiz yanıtlanır.", 11.sp, Px.Sub, maxLines = 4)
            Spacer(Modifier.height(6.dp))
            val at = deleteAt
            if (at != null) {
                PT("Silme talebin var: ${DATE.format(Date(at + 30L * 86_400_000))} tarihinde hesabın anonimleştirilecek.", 12.sp, Color(0xFFFF9A7A), maxLines = 3)
                Spacer(Modifier.height(4.dp))
                PxButton("Silme Talebimi İptal Et", Modifier.fillMaxWidth(), color = Px.Dark, height = 36.dp, size = 12.sp) {
                    Account.cancelDelete { e -> Toaster.show(e ?: "Silme Talebin İptal Edildi", e == null); if (e == null) deleteAt = null }
                }
            } else {
                var ask by remember { mutableStateOf(false) }
                PxButton(if (ask) "Emin Misin? 30 Gün Sonra Hesabın Silinir" else "Hesabımın Silinmesini İste", Modifier.fillMaxWidth(), color = Px.Red, height = 36.dp, size = 12.sp) {
                    if (!ask) { ask = true; return@PxButton }
                    ask = false
                    Account.requestDelete { e -> Toaster.show(e ?: "Silme Talebin Alındı", e == null); if (e == null) deleteAt = System.currentTimeMillis() }
                }
                PT("30 gün içinde iptal edebilirsin. Sonra ad, e-posta, fotoğraf, mesajlar ve oyun kaydın silinir; satın alma kayıtları yasal süre boyunca anonim saklanır.", 10.sp, Px.Sub, maxLines = 4)
            }
        }
    }
    when (dialog) {
        "purchases" -> PurchasesDialog { dialog = null }
        "data" -> MyDataDialog { dialog = null }
    }
}

@Composable
internal fun PurchasesDialog(close: () -> Unit) {
    var list by remember { mutableStateOf<JSONArray?>(null) }
    var err by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { Account.myPurchases { r -> r.onSuccess { list = it }.onFailure { err = it.message.orEmpty() } } }
    PxDialog("Satın Almalarım", close, width = 640.dp) {
        Column(Modifier.fillMaxWidth().heightIn(max = 230.dp).verticalScroll(rememberScrollState())) {
            val l = list
            when {
                err.isNotEmpty() -> PT(err, 12.sp, Color(0xFFFF7A6A), maxLines = 3)
                l == null -> PT("Yükleniyor…", 12.sp, Px.Sub)
                l.length() == 0 -> PT("Henüz bir satın alman yok.", 12.sp, Px.Sub)
                else -> for (i in 0 until l.length()) {
                    val o = l.getJSONObject(i)
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).background(Px.PanelDark).padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            PT(o.optString("title") + if (o.optBoolean("test")) " (test)" else "", 13.sp, Px.Text, maxLines = 2)
                            PT("Sipariş: ${o.optString("order")} · ${DATE.format(Date(o.optLong("at")))}", 10.sp, Px.Sub, maxLines = 2)
                        }
                        PT("₺" + "%.2f".format(o.optDouble("price")).replace('.', ','), 14.sp, Px.Clan)
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        PT("Teslimle ilgili sorunlar için Ayarlar > Destek > Ödeme.", 11.sp, Px.Sub, maxLines = 2)
    }
}

@Composable
internal fun MyDataDialog(close: () -> Unit) {
    val ctx = LocalContext.current
    var data by remember { mutableStateOf<JSONObject?>(null) }
    var err by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { Account.myData { r -> r.onSuccess { data = it }.onFailure { err = it.message.orEmpty() } } }
    PxDialog("Sunucudaki Verilerim", close, width = 680.dp) {
        PT("KVKK m.11 kapsamında sunucuda seninle ilgili tutulan verilerin özeti. Cihazındaki oyun ayarları yalnız telefonunda durur.", 11.sp, Px.Sub, maxLines = 3)
        Spacer(Modifier.height(4.dp))
        Column(Modifier.fillMaxWidth().heightIn(max = 200.dp).background(Color(0xCC0E0D0A)).verticalScroll(rememberScrollState()).padding(8.dp)) {
            val d = data
            when {
                err.isNotEmpty() -> PT(err, 12.sp, Color(0xFFFF7A6A), maxLines = 3)
                d == null -> PT("Yükleniyor…", 12.sp, Px.Sub)
                else -> androidx.compose.material3.Text(d.toString(2), color = Px.Text,
                    style = androidx.compose.ui.text.TextStyle(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, fontSize = 10.sp))
            }
        }
        Spacer(Modifier.height(6.dp))
        PxButton("Paylaş / Kaydet", Modifier.fillMaxWidth(), color = Px.Blue, height = 36.dp, size = 13.sp, enabled = data != null, icon = "globe") {
            val d = data ?: return@PxButton
            quiet {
                ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("application/json")
                    .putExtra(Intent.EXTRA_SUBJECT, "Zenvex Online verilerim").putExtra(Intent.EXTRA_TEXT, d.toString(2)), null))
            }
        }
    }
}

// =========================================================================== şikâyet ve fotoğraf bildirimi
/** Profilden şikâyet: hukuka aykırı içerik ve telif bildirimleri de buradan yapılır (5651 m.9, 5846 Ek m.4). */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun ReportDialog(target: Long, name: String, close: () -> Unit) {
    var reason by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    PxDialog("Şikâyet Et: $name", close, width = 620.dp) {
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            for (r in REPORT_REASONS) {
                val on = reason == r
                Box(Modifier.clip(RoundedCornerShape(3.dp)).background(if (on) Color(0xFFB0402E) else Color(0xCC5A2420))
                    .border(if (on) 2.dp else 0.dp, if (on) Color.White else Color.Transparent, RoundedCornerShape(3.dp))
                    .clickable { reason = r }.padding(horizontal = 9.dp, vertical = 7.dp)) { PT(r, 12.sp) }
            }
        }
        Spacer(Modifier.height(6.dp))
        Field(note, { if (it.length <= 200) note = it }, "Ne oldu? Telif bildiriminde eserin sana ait olduğunu belirt (en çok 200 harf)", Modifier.fillMaxWidth())
        Row(verticalAlignment = Alignment.CenterVertically) {
            PT("${note.length}/200", 10.sp, Px.Sub, Modifier.weight(1f))
            LegalLink("content", "Bildirim Usulü")
        }
        Spacer(Modifier.height(4.dp))
        PxButton("Şikâyet Et", Modifier.fillMaxWidth(), color = Px.Red, height = 38.dp, size = 13.sp, enabled = reason.isNotEmpty()) {
            Account.report(target, reason, note) { e -> if (e != null) Toaster.show(e, false) else Toaster.show("Şikâyetin Yöneticilere İletildi") }
            close()
        }
    }
}

/** Profil fotoğrafı seçmeden önce: herkese açık olduğu ve hak sahipliği sorumluluğu (5846, kişilik hakları, KVKK). */
@Composable
fun PhotoNoticeDialog(close: () -> Unit, proceed: () -> Unit) {
    var ok by remember { mutableStateOf(false) }
    PxDialog("Profil Fotoğrafı", close, width = 560.dp) {
        LegalPara("- Profil fotoğrafın tüm oyunculara görünür.")
        LegalPara("- Yalnız sana ait ya da kullanma hakkına sahip olduğun bir fotoğraf yükle. Başkasının fotoğrafını izinsiz, telifli görselleri (film, oyun, sanatçı görselleri vb.) ya da müstehcen, şiddet içeren, nefret söylemi içeren görselleri yükleme.")
        LegalPara("- Fotoğrafında kimlik, adres, telefon gibi kişisel bilgiler görünmesin.")
        LegalPara("- Kurallara aykırı fotoğraflar bildirim üzerine kaldırılır; tekrarında hesap yaptırımı uygulanır.")
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { LegalLink("terms"); LegalLink("privacy") }
        LegalCheck(ok, "Bu fotoğrafı yükleme hakkına sahibim ve kuralları kabul ediyorum.") { ok = it }
        Spacer(Modifier.height(4.dp))
        PxButton("Fotoğraf Seç", Modifier.fillMaxWidth(), color = Px.Blue, height = 38.dp, size = 13.sp, enabled = ok) { close(); proceed() }
    }
}

/** Hesap açma / girme ekranındaki zorunlu onay (aydınlatma ayrı bir bilgilendirmedir, onaya bağlı değildir). */
@Composable
fun AccountTerms(checked: Boolean, onChange: (Boolean) -> Unit) {
    LegalCheck(checked, "Kullanım Şartları'nı okudum ve kabul ediyorum.") { onChange(it) }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { LegalLink("terms"); LegalLink("privacy", "Aydınlatma Metni") }
}
