package com.zenvex.online.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import com.zenvex.online.game.Account
import com.zenvex.online.game.GameSession
import com.zenvex.online.game.I18n
import com.zenvex.online.game.LocalServer
import com.zenvex.online.game.Mode
import com.zenvex.online.game.Native
import com.zenvex.online.game.Online
import com.zenvex.online.net.Supa
import java.time.LocalDateTime
import java.time.ZoneOffset
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assume
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * Oyun içi Compose HUD'unun (kısayollar, mağaza/posta/menü, altın+elmas, etkinlik afişi, cepler, sohbet çubuğu, bildirim)
 * küçük telefon ekranında çakışma denetimi: 1600×720 piksel, 320 dpi → 800×360 dp (en dar yaygın yatay ekran).
 */
class HudShotsTest {
    init { com.zenvex.online.game.Mode.force = true; Motion.on = false }   // çevrimiçi sürümün ekranları

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 1600, screenHeight = 720, xdpi = 320, ydpi = 320, density = Density.XHIGH,
            orientation = ScreenOrientation.LANDSCAPE, softButtons = false),
        theme = "android:Theme.Material.NoActionBar.Fullscreen",
    )

    @Test fun hudSmallPhone() {
        org.junit.Assume.assumeTrue("libzenvex.so yok", runCatching { com.zenvex.online.game.Native.toString().isNotEmpty() }.getOrDefault(false))
        Demo.on = true
        com.zenvex.online.game.GameSession.initPreview(paparazzi.context)
        com.zenvex.online.game.Account.previewLogin(1234567L)
        com.zenvex.online.game.GameSession.cmd("cheat", "text" to "level 12")
        com.zenvex.online.game.GameSession.cmd("cheat", "text" to "gold 1234567")
        com.zenvex.online.game.GameSession.cmd("cheat", "text" to "gems 98765")
        Toaster.show("Doktor yaralarını sardı (-20 altın)")
        paparazzi.snapshot {
            Box(Modifier.fillMaxSize().background(Color(0xFF2E3A26))) {
                Hud {}
                ToastHost()
            }
        }
    }

    /** Öğretici: çanta tuşunda dokun eli (yerleşimi kaydırmadan) ve en üst katmandaki konuşma balonu */
    @Test fun hudTutorialBag() = tutorialShot("g4", "Alttaki parlayan çanta tuşuna dokun, üstteki Üret düğmesine bas ve Şifa sekmesinden Bandaj'ı üret.")

    /** Öğretici: yetenek tuşu işaretliyken sol üst tuşlar arası boşluk değişmemeli */
    @Test fun hudTutorialSkills() = tutorialShot("g6e", "Sol üstteki parlayan mor Yetenekler tuşuna dokun: ağaç açılır, düğümleri elmasla açarsın.")

    private fun tutorialShot(step: String, msg: String) {
        org.junit.Assume.assumeTrue("libzenvex.so yok", runCatching { com.zenvex.online.game.Native.toString().isNotEmpty() }.getOrDefault(false))
        Demo.on = true
        com.zenvex.online.game.GameSession.initPreview(paparazzi.context)
        com.zenvex.online.game.Account.previewLogin(1234567L)
        com.zenvex.online.game.GameSession.cmd("cheat", "text" to "guide $step")
        com.zenvex.online.game.HudLayout.tutMsg = msg
        com.zenvex.online.game.HudLayout.tutAlpha = 1f
        com.zenvex.online.game.HudLayout.tutTop = 0.14f
        paparazzi.snapshot {
            Box(Modifier.fillMaxSize().background(Color(0xFF2E3A26))) { Hud {} }
        }
        com.zenvex.online.game.HudLayout.tutMsg = ""
    }

    /** Hesap penceresi (yeni hesap / giriş): küçük yatay telefonda düğmeler ekranda kalmalı */
    @Test fun accountNewSmallPhone() { paparazzi.snapshot { AccountDialog(false) {} } }

    /** Klan deposundan gönder penceresi: alanlar ve Gönder tuşu küçük ekranda görünmeli */
    @Test fun clanSendSmallPhone() {
        val c = org.json.JSONObject().put("members", org.json.JSONArray((1..9).map { org.json.JSONObject().put("id", it).put("name", "Üye $it") }))
        val item = org.json.JSONObject().put("id", "wood").put("name", "Odun").put("n", 120)
        paparazzi.snapshot { DepotSend(c, item, {}, {}) }
    }

    /** Ayarlar: her sekme küçük ekranda kaydırmadan tek alanda sığmalı */
    @Test fun settingsGerman() = foreign("de")
    @Test fun settingsRussian() = foreign("ru")
    private fun foreign(code: String) {
        com.zenvex.online.game.I18n.load(paparazzi.context, code)
        try { settingsTab(1) } finally { com.zenvex.online.game.I18n.install("tr", emptyMap()) }
    }

    private fun settingsTab(i: Int) {
        com.zenvex.online.game.Legal.init(paparazzi.context)
        Demo.on = true
        com.zenvex.online.game.GameSession.initPreview(paparazzi.context)
        com.zenvex.online.game.Account.previewLogin(1234567L)
        val owner = object : androidx.activity.result.ActivityResultRegistryOwner {
            override val activityResultRegistry = object : androidx.activity.result.ActivityResultRegistry() {
                override fun <I, O> onLaunch(requestCode: Int, contract: androidx.activity.result.contract.ActivityResultContract<I, O>, input: I, options: androidx.core.app.ActivityOptionsCompat?) {}
            }
        }
        paparazzi.snapshot {
            androidx.compose.runtime.CompositionLocalProvider(androidx.activity.compose.LocalActivityResultRegistryOwner provides owner) { SettingsScreen({}, initialTab = i) }
        }
    }
    @Test fun settingsGraphics() = settingsTab(0)
    @Test fun settingsControls() = settingsTab(1)
    @Test fun settingsSound() = settingsTab(2)
    @Test fun settingsNotif() = settingsTab(3)
    @Test fun settingsAccount() = settingsTab(4)
    @Test fun settingsSupport() = settingsTab(5)
    @Test fun settingsLanguage() = settingsTab(6)
    @Test fun settingsLegal() = settingsTab(7)

    // ------------------------------------------------------------------ yasal pencereler (küçük yatay telefon)
    private fun legal() {
        com.zenvex.online.game.Legal.init(paparazzi.context)
        Demo.on = false
        com.zenvex.online.game.Legal.noticeSeen.value = true
        com.zenvex.online.game.Legal.termsNeeded.value = false
        com.zenvex.online.game.Store.confirm.value = null
        com.zenvex.online.game.Legal.open.value = null
    }
    private fun bg(content: @androidx.compose.runtime.Composable () -> Unit) =
        paparazzi.snapshot { Box(Modifier.fillMaxSize().background(Color(0xFF2E3A26))) { content() } }

    /** İlk açılış KVKK aydınlatması */
    @Test fun legalNotice() { legal(); com.zenvex.online.game.Legal.noticeSeen.value = false; bg { LegalHost() } }

    /** Güncellenen Kullanım Şartları'nın yeniden onayı */
    @Test fun legalTermsUpdate() {
        legal(); com.zenvex.online.game.Account.previewLogin(1234567L); com.zenvex.online.game.Legal.termsNeeded.value = true
        bg { LegalHost() }
    }

    /** Satın alma öncesi bilgilendirme ve onay (aylık kart) */
    @Test fun legalPurchaseConfirm() {
        legal()
        com.zenvex.online.game.Store.state.value = org.json.JSONObject(javaClass.getResource("/Store.json")!!.readText())
        com.zenvex.online.game.Store.confirm.value = "card_month"
        bg { LegalHost() }
    }

    /** Tam ekran yasal metin okuyucu */
    @Test fun legalReader() { legal(); com.zenvex.online.game.Legal.open.value = "presale"; bg { LegalHost() } }

    /** Profil fotoğrafı yükleme bildirimi */
    @Test fun legalPhotoNotice() { legal(); bg { PhotoNoticeDialog({}) {} } }

    /** Profilden şikâyet (hukuka aykırı içerik / telif) */
    @Test fun legalReport() { legal(); bg { ReportDialog(1000002L, "Veli") {} } }
}

/**
 * Öteki ekran testlerinde olmayan ekranlar: klan sekmeleri, posta, sohbet, arkadaşlar, takas, garaj, ölüm, menü, köpek,
 * yasak, bağlantı yok, izin, hukuk pencereleri. Sunucu yanıtları hazırdır ([Supa.preview]); hiçbir istek ağa çıkmaz.
 */
class MoreScreensTest {
    init { com.zenvex.online.game.Mode.force = true; Motion.on = false }   // çevrimiçi sürümün ekranları

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 2340, screenHeight = 1080, orientation = ScreenOrientation.LANDSCAPE, softButtons = false),
        theme = "android:Theme.Material.NoActionBar.Fullscreen",
    )

    private val now = System.currentTimeMillis()

    @Before fun canned() {
        Supa.preview = mapOf(
            "zx_clans" to """[{"id":1,"name":"Gece Nöbeti","level":6,"title":"Seçkin","members":31,"cap":42,"top":1},{"id":2,"name":"Kurt Sürüsü","level":4,"title":"Savaşçı","members":18,"cap":36,"top":2},{"id":3,"name":"Son Kale","level":2,"title":"Acemi","members":7,"cap":32,"top":0}]""",
            "zx_clan_invites" to """[{"id":2,"name":"Kurt Sürüsü","level":4,"by":"Bozkurt"}]""",
            "zx_my_purchases" to """[{"title":"500 Elmas","order":"GPA.0000-0000-0000-00000","at":$now,"price":89.99},{"title":"Sezon 2 Bileti","order":"GPA.0000-0000-0000-00001","at":$now,"price":149.99,"test":true}]""",
            "zx_my_data" to """{"hesap":{"isim":"Karanlık","oluşturma":"2026-10-24"},"kayıtlar":[{"sunucu":"n1","seviye":27}],"satın_almalar":0}""",
            "zx_friends" to """{"incoming":[{"id":9,"name":"Toprak","level":12,"avatar":4}],"friends":[{"id":5,"name":"Bozkurt","level":33,"avatar":2,"frame":"lv25","online":true,"unread":2},{"id":6,"name":"Gölge","level":18,"avatar":3,"online":false}],"outgoing":[{"name":"Ayaz"}]}""",
            "zx_vehicle_orders" to """[{"name":"Nightstalker","item":"veh_moto","ready":${now + 420_000}}]""",
        )
    }

    @After fun clear() { Supa.preview = null; Online.trade.value = null; Online.chat.clear() }

    private fun core() {
        Assume.assumeTrue("libzenvex.so yok", runCatching { Native.toString().isNotEmpty() }.getOrDefault(false))
        GameSession.initPreview(paparazzi.context)
        for (t in listOf("level 25", "gold 40000", "item medkit 4", "item w_katana 1", "item wood 30", "item v_wheel 2", "item v_engine 1"))
            GameSession.cmdNoSave("cheat", "text" to t)
    }

    private fun shot(name: String? = null, body: @androidx.compose.runtime.Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) = paparazzi.snapshot(name) {
        Box(Modifier.fillMaxSize().background(Color(0xFF2E3A26))) { body() }
    }

    private val clan = JSONObject("""{"id":1,"name":"Gece Nöbeti","color":0,"level":6,"title":"Seçkin","xp":182000,"need":260000,"prev":150000,"gold":48250,
        "boosts":{"dmg":3,"xp":2,"speed":1},"officer_send":true,"motto":"Gün doğana kadar buradayız","top":1,"cap":42,"week_xp":61200,"member_count":4,
        "members":[{"id":1,"name":"Karanlık","avatar":1,"rank":3,"level":41,"online":true,"week_xp":21400},{"id":5,"name":"Bozkurt","avatar":2,"rank":2,"level":33,"online":true,"week_xp":18200},
          {"id":6,"name":"Gölge","avatar":3,"rank":1,"level":18,"online":false,"week_xp":12100},{"id":7,"name":"Yılmaz","avatar":4,"rank":0,"level":9,"online":false,"week_xp":0,"muted_until":"2027-01-01"}],
        "depot":[{"id":"medkit","n":34},{"id":"titan_shard","n":8},{"id":"wood","n":420},{"id":"w_ak47","n":2}],
        "log":[{"text":"Bozkurt depoya 30× wood bıraktı"},{"text":"Klan görevi bitti: 50.000 XP. Depoya 2.000 altın geldi"},{"text":"Karanlık Devlet Üssü 4'ü ele geçirdi"}],
        "quests":[{"title":"Haftalık Av: 1000 Zombi","n":1240,"goal":1000,"reward":"5.000 Klan XP"},{"title":"Tecrübe Yağmuru: 50.000 XP","n":41200,"goal":50000,"reward":"Depoya 2.000 Altın"},{"title":"Birlik: 10 Aktif Üye","n":4,"goal":10,"reward":"Depoya 5 Can İksiri"}]}""")

    @Test fun clanTabs() {
        core()
        for ((i, n) in listOf("genel", "uyeler", "depo", "gorevler", "guclendirme", "kayit").withIndex())
            shot(n) { PxFrame("Klan", "people", {}) { ClanView(clan, 3, true, i) {} } }
    }

    @Test fun clanNone() = shot { PxFrame("Klan", "people", {}) { NoClanView {} } }

    @Test fun mail() {
        val l = JSONArray("""[{"id":3,"title":"Yeni Sezon Başladı","from":"Zenvex","body":"Sezon 2: Buz Kıran başladı! Yeni bilet ödülleri, sezon görevleri ve sezona özel kaplamalar seni bekliyor.","kind":"event","read":false,"expires":${now + 29 * 86_400_000L}},
            {"id":2,"title":"Klan Deposundan","from":"Gece Nöbeti","body":"Baskından önce al","kind":"clan","read":true,"items":[{"id":"medkit","n":5}],"expires":${now + 2 * 86_400_000L}},
            {"id":1,"title":"Hoş geldin!","from":"Sistem","body":"Zenvex Online'a hoş geldin. Başlangıç hediyen ekte.","kind":"reward","read":true,"gold":250,"gems":15,"favorite":true,"items":[{"id":"bandage","n":5},{"id":"food","n":3}]}]""")
        shot("dolu") { MailView(l, "", true, {}, {}, {}, {}) }
        shot("bos") { MailView(JSONArray(), "", true, {}, {}, {}, {}) }
        shot("izin") { NotifPermissionView({}, {}) }
    }

    @Test fun chat() {
        Account.previewLogin(1)
        Account.levels["n1"] = 20
        fun line(ch: String, n: String, t: String, mine: Boolean = false) { Online.chat += Online.ChatLine(ch, n, t, if (ch == "global") "GCE" else "", mine, now, 2, "lv25", if (mine) "" else "a5") }
        line("global", "Bozkurt", "Limana giden var mı?"); line("global", "Karanlık", "Ben geliyorum, kuzey kapısında bekle", true); line("global", "Ayaz", "Titan çıktı, çöle gelin!")
        Online.chat += Online.ChatLine("system", "Sistem", "Üs Fırtınası etkinliği başladı", "", false, now)
        for ((i, n) in listOf("genel", "klan", "ozel", "sistem").withIndex())
            shot(n) { ChatPanel(Modifier.align(Alignment.CenterStart).padding(20.dp).width(430.dp).height(360.dp), {}, null, i) }
    }

    @Test fun trade() {
        core()
        val base = Online.TradeState("s", "a5", "Bozkurt", emptyList(), listOf(Online.TradeItem("titan_shard", 3), Online.TradeItem("coin", 2500)), false, false, false, 1, now - 60_000)
        for ((n, st) in listOf("bekliyor" to null, "teklif" to base, "hazir" to base.copy(myOk = true, theirOk = true), "degisti" to base.copy(myOk = true, changedAfterReady = true), "bitti" to base.copy(done = true))) {
            Online.trade.value = st
            shot(n) { TradeScreen {} }
        }
    }

    @Test fun garage() { core(); shot { GarageScreen {} } }
    @Test fun dog() { core(); shot("yok") { DogDialog {} }; GameSession.cmdNoSave("cheat", "text" to "dog 3"); shot("var") { DogDialog {} } }
    @Test fun menu() { core(); shot { SideMenu({}, {}) {} } }
    @Test fun dead() { core(); shot { DeadDialog({}) {} } }
    @Test fun amount() = shot { AmountDialog(AmountAsk("put", 3, 30, 12, "Sandığa Koy"), {}) {} }
    @Test fun rename() { Account.name.value = "Karanlık"; shot { RenameDialog {} } }
    @Test fun ban() = shot { BanScreen("2027-01-05 18:00|Hile kullanımı") }
    @Test fun noConnection() = shot { NoConnectionScreen() }
    @Test fun splash() = shot { SplashScreen {} }
    @Test fun loading() = shot { LoadingScreen {} }
    @Test fun legalWindows() { shot("satinalma") { PurchasesDialog {} }; shot("verilerim") { MyDataDialog {} } }

    /** Bilet kaplamaları: 12 sezonun karakter ve araç kaplaması bilet ekranında boş çıkmamalı */
    @Test fun seasonSkins() {
        core()
        com.zenvex.online.game.Model3D.initSync(paparazzi.context)
        shot {
            androidx.compose.foundation.layout.Column(Modifier.padding(12.dp)) {
                for (k in listOf("sk_s", "vs_s")) androidx.compose.foundation.layout.Row {
                    for (n in 2..13) androidx.compose.foundation.layout.Column(Modifier.padding(4.dp)) {
                        SkinPreview("$k%02d".format(n), Modifier.width(60.dp).height(60.dp), 1f, small = true)
                        PT("$n", 11.sp, Px.Text)
                    }
                }
            }
        }
    }

    /** Uzun çeviriler (Almanca, Rusça) ve sağdan sola Arapça: tuşlar ve sekmeler kesilmemeli */
    @Test fun languages() {
        core()
        try {
            for (code in listOf("de", "ru", "ar")) {
                I18n.load(paparazzi.context, code)
                shot("${code}_klan") { PxFrame("Klan", "people", {}) { ClanView(clan, 3, true, 0) {} } }
                shot("${code}_klan_kayit") { PxFrame("Klan", "people", {}) { ClanView(clan, 3, true, 5) {} } }
                shot("${code}_menu") { SideMenu({}, {}) {} }
                shot("${code}_olum") { DeadDialog({}) {} }
            }
        } finally { I18n.install("tr", emptyMap()) }
    }
}

/** Çevrimdışı sürümün ekranları, en dar yaygın yatay ekranda (800×360 dp): klan, sohbet, mağaza ve hesap izi kalmamalı */
class OfflineShotsTest {
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 1600, screenHeight = 720, xdpi = 320, ydpi = 320, density = Density.XHIGH,
            orientation = ScreenOrientation.LANDSCAPE, softButtons = false),
        theme = "android:Theme.Material.NoActionBar.Fullscreen",
    )

    private val now = LocalDateTime.of(2027, 1, 18, 12, 0).toInstant(ZoneOffset.ofHours(3)).toEpochMilli()

    @Before fun start() {
        Mode.force = false; Motion.on = false
        org.junit.Assume.assumeTrue("libzenvex.so yok", runCatching { com.zenvex.online.game.Native.toString().isNotEmpty() }.getOrDefault(false))
        Demo.on = true
        LocalServer.clock = { now }
        LocalServer.readSave = { "" }
        val dir = java.io.File.createTempFile("yerel", "").apply { delete(); mkdirs(); deleteOnExit() }
        LocalServer.init(dir, """{"level":14,"kills":812,"play_time":40000}""")
        LocalServer.call("zx_register", JSONObject().put("p_name", "Deniz"))
        LocalServer.call("zx_event_score", JSONObject().put("p_points", 4200))
        GameSession.initPreview(paparazzi.context)
        GameSession.server.value = com.zenvex.online.game.SERVERS[0]
        for (t in listOf("level 14", "gold 48210", "gems 640")) GameSession.cmd("cheat", "text" to t)
        Account.previewLogin(LocalServer.ID); Account.name.value = "Deniz"
        Account.profile.value = JSONObject(LocalServer.call("zx_login", JSONObject()))
    }

    @After fun end() { Mode.force = null; GameSession.server.value = com.zenvex.online.game.SERVERS[0]; Demo.on = false; LocalServer.clock = System::currentTimeMillis; I18n.install("tr", emptyMap()) }

    private fun shot(content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) =
        paparazzi.snapshot { Box(Modifier.fillMaxSize().background(Color(0xFF2E3A26))) { content() } }

    @Test fun lobby() = shot { LobbyScreen({}, 0) }
    @Test fun nameDialog() = shot { NameDialog {} }
    @Test fun hud() = shot { Hud {} }
    @Test fun sideMenu() = shot { SideMenu({}, {}) {} }
    @Test fun playerSettings() = shot { SettingsScreen({}, initialTab = 4) }
    @Test fun legalSettings() = shot { SettingsScreen({}, initialTab = 7) }
    private fun board() = JSONObject(LocalServer.call("zx_event_board", JSONObject()))
    @Test fun eventGoals() = shot { EventView(board(), "", now, {}) }
    @Test fun eventGoalsGerman() { I18n.load(paparazzi.context, "de"); shot { EventView(board(), "", now, {}) } }
    @Test fun mailbox() { val l = org.json.JSONArray(LocalServer.call("zx_mail_list", JSONObject())); shot { MailView(l, "", true, {}, {}, {}, {}) } }
    @Test fun pass() { GameSession.cmdNoSave("pass_sync", "season" to 2, "normal" to false, "elite" to false)
        shot { PassView(GameSession.ui("pass"), "Sezon 2: Buz Kıran", now + 1_123_200_000L, now, {}, {}, {}, { _, _, _ -> }) } }
    @Test fun profile() { val p = JSONObject(LocalServer.call("zx_profile_view", JSONObject())); shot { PlayerProfileView(p, "", true, {}, {}) {} } }
    @Test fun news() = shot { NewsDialog(3) {} }
}

/** Arayüz görselleri: sahne arka planları, amblem, metal çerçeveli pencere, bakım ekranı, HUD tuşları. */
class UiArtShotsTest {
    init { com.zenvex.online.game.Mode.force = true; Motion.on = false }   // çevrimiçi sürümün ekranları

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 2340, screenHeight = 1080, orientation = ScreenOrientation.LANDSCAPE, softButtons = false),
        theme = "android:Theme.Material.NoActionBar.Fullscreen",
    )

    @Test
    fun maintenance() {
        paparazzi.snapshot { MaintenanceScreen("Yeni Bölgeler Ekleniyor. Yarım Saat İçinde Dönüyoruz!") }
    }

    @Test
    fun lobbyArtAndDialog() {
        paparazzi.snapshot {
            SceneBackground("bg_craft", 0f, dim = 0.3f, zoom = 1.75f, ax = 0.97f, ay = 0.55f, drift = 0.03f) {
                Row(Modifier.align(Alignment.TopCenter).padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    GameLogo(62.dp)
                }
                Row(Modifier.align(Alignment.BottomStart).padding(20.dp)) {
                    for (b in listOf("btn_attack", "btn_roll", "btn_chat", "btn_drive", "btn_drive2", "btn_swap", "btn_hand"))
                        ArtImage(b, Modifier.padding(4.dp).size(72.dp))
                }
            }
        }
    }

    @Test
    fun metalDialog() {
        paparazzi.snapshot { SceneBackground("bg_craft", null, dim = 0.3f) { Box(Modifier.fillMaxSize()) { NewsDialog {} } } }
    }

    @Test
    fun rulesDialog() {
        paparazzi.snapshot { SceneBackground("bg_craft", null, dim = 0.3f) { Box(Modifier.fillMaxSize()) { NewsDialog(4) {} } } }
    }

    @Test
    fun craftBackground() {
        paparazzi.snapshot { ScreenFrame("ÜRETİM", "craft", {}, bg = "bg_craft") { PT("Tarifler", 20.sp, Px.Text) } }
    }
}

/**
 * Arayüz ekran görüntüleri (emülatörsüz). Örnek veriler Rust'tan üretilir:
 * cd Rust && ZX_DUMP_UI=../Android/build/Samples cargo test dump_ui
 * Çalıştırma: gradle recordPaparazziDebug -x cargoBuild → src/test/snapshots/images
 */
class UiShotsTest {
    init { com.zenvex.online.game.Mode.force = true; Motion.on = false }   // çevrimiçi sürümün ekranları

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 2340, screenHeight = 1080, orientation = ScreenOrientation.LANDSCAPE, softButtons = false),
        theme = "android:Theme.Material.NoActionBar.Fullscreen",
    )

    private fun sample(name: String) = JSONObject(javaClass.getResource("/$name.json")!!.readText())

    /** 3B karakter vitrini (lobi, karakterler, çanta): yerel kütüphane varsa modeller anında çizilir */
    @org.junit.Before
    fun models() {
        if (runCatching { com.zenvex.online.game.Native.toString().isNotEmpty() }.getOrDefault(false))
            com.zenvex.online.game.Model3D.initSync(paparazzi.context)
    }

    @Test
    fun buttonsAndToasts() {
        paparazzi.snapshot {
            androidx.compose.foundation.layout.Column(
                androidx.compose.ui.Modifier.background(androidx.compose.ui.graphics.Color(0xFF2A3020)).padding(24.dp),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(14.dp),
            ) {
                androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
                    PxButton("OYNA", color = Px.Green, size = 22.sp, height = 56.dp) {}
                    PxButton("Satın Al", color = Px.Blue) {}
                    PxButton("Sil", color = Px.Red) {}
                    PxButton("Kilitli", enabled = false) {}
                    PxButton("Harita", icon = "map", color = Px.Dark) {}
                    PxIcon("mail", badge = 3) {}
                    PxIcon("bag", size = 54.dp) {}
                }
                ToastPlate("Doktor yaralarını sardı (-20 altın)", Px.Clan, "coin")
                ToastPlate("Yeni dostun seninle! Köpek seni takip edecek.", Px.Name, "check")
                ToastPlate("30 altın gerekli", androidx.compose.ui.graphics.Color(0xFFE0483C), "close")
            }
        }
    }

    @Test fun shopFeatured() { val d = sample("store"); paparazzi.snapshot { ShopView(d, true, d.optLong("now"), 0, {}) {} } }
    @Test fun shopGems() { val d = sample("store"); paparazzi.snapshot { ShopView(d, true, d.optLong("now"), 1, {}) {} } }
    @Test fun shopCards() { val d = sample("store"); paparazzi.snapshot { ShopView(d, true, d.optLong("now"), 3, {}) {} } }
    @Test fun merchantSell() { val d = sample("merchant"); paparazzi.snapshot { MerchantView(d, 1, {}, {}, {}, {}, {}) } }
    @Test fun merchantOdds() { val d = sample("merchant"); paparazzi.snapshot { MerchantView(d, 2, {}, {}, {}, {}, {}) } }
    @Test fun characters() { val d = sample("characters"); paparazzi.snapshot { CharactersView(d, {}, {}) {} } }

    /** Yönetici paneli (V19 düzeni): genel bakış, posta, dünya */
    @Test fun adminHome() { com.zenvex.online.game.Account.admin.value = true; paparazzi.snapshot { DevMenu({}, 0) } }
    @Test fun adminMail() { com.zenvex.online.game.Account.admin.value = true; paparazzi.snapshot { DevMenu({}, 5) } }
    @Test fun adminWorld() { com.zenvex.online.game.Account.admin.value = true; paparazzi.snapshot { DevMenu({}, 9) } }

    @Test
    fun skillTree() {
        val data = sample("tree")
        paparazzi.snapshot { TreeView(data) {} }
    }

    /** Çanta yarı saydam: arkada oyun görünsün diye çimen renginde zemin üstüne çizilir. */
    @Test
    fun bagScreen() {
        val data = sample("inventory")
        paparazzi.snapshot {
            androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.background(androidx.compose.ui.graphics.Color(0xFF3E5A2A))) {
                BagView(data, 0, true, {}, { _, _ -> com.zenvex.online.game.GameSession.Reply(true, "") }) {}
            }
        }
    }

    /** Kişisel üste sandık açıkken: solda sandık içeriği. */
    @Test
    fun bagChestScreen() {
        val data = sample("inventory")
        val chest = sample("chest")
        paparazzi.snapshot {
            androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.background(androidx.compose.ui.graphics.Color(0xFF3E5A2A))) {
                BagView(data, 0, true, {}, { _, _ -> com.zenvex.online.game.GameSession.Reply(true, "") }, chest = chest) {}
            }
        }
    }

    @Test
    fun worldMap() {
        val bmp: android.graphics.Bitmap = android.graphics.BitmapFactory.decodeStream(javaClass.getResourceAsStream("/Map.png"))
        val img = bmp.copy(android.graphics.Bitmap.Config.ARGB_8888, false).asImageBitmap()
        val w = sample("world")
        val me = sample("player")
        val fog = fogMask(sample("fog"))
        val marks = mapMarks(w, JSONObject()) + baseMarks(sample("bases")) +
            MapMark(me.getDouble("x").toFloat() + 900f, me.getDouble("y").toFloat() - 1400f, 3, "Gizemli Ağaç")
        paparazzi.snapshot {
            WorldMapView(img, fog, w, me.getDouble("x").toFloat(), me.getDouble("y").toFloat(), 3, marks, {})
        }
    }

    /** V12 büyücü haritası: bölgeye dokununca kart (yaratıklar, ganimet, seviye, ücret); kilitli bölge */
    @Test
    fun wizardMap() {
        val bmp: android.graphics.Bitmap = android.graphics.BitmapFactory.decodeStream(javaClass.getResourceAsStream("/Map.png"))
        val img = bmp.copy(android.graphics.Bitmap.Config.ARGB_8888, false).asImageBitmap()
        val items = itemNames(sample("world"))
        paparazzi.snapshot { WizardMapView(sample("areas"), items, img, {}, initial = 2) {} }
    }

    @Test
    fun wizardMapLocked() {
        val bmp: android.graphics.Bitmap = android.graphics.BitmapFactory.decodeStream(javaClass.getResourceAsStream("/Map.png"))
        val img = bmp.copy(android.graphics.Bitmap.Config.ARGB_8888, false).asImageBitmap()
        paparazzi.snapshot { WizardMapView(sample("areas"), itemNames(sample("world")), img, {}, initial = 6) {} }
    }

    /** V18: kamp karakterleri ve önemli yerler etiketli (nerede ne olduğu belli) */
    @Test
    fun worldMapLabels() {
        val bmp: android.graphics.Bitmap = android.graphics.BitmapFactory.decodeStream(javaClass.getResourceAsStream("/Map.png"))
        val img = bmp.copy(android.graphics.Bitmap.Config.ARGB_8888, false).asImageBitmap()
        val w = sample("world")
        val me = sample("player")
        val mx = me.getDouble("x").toFloat(); val my = me.getDouble("y").toFloat()
        val npcs = org.json.JSONArray()
            .put(org.json.JSONArray().put("Tüccar Marco").put("Tüccar").put(mx + 420.0).put(my - 260.0).put(1))
            .put(org.json.JSONArray().put("Yaşlı Silas").put("Görevci").put(mx - 380.0).put(my - 120.0).put(2))
            .put(org.json.JSONArray().put("Doktor Elena").put("Doktor").put(mx - 120.0).put(my + 360.0).put(3))
            .put(org.json.JSONArray().put("Tamirci Viktor").put("Tamirci").put(mx + 90.0).put(my - 520.0).put(4))
        w.put("npcs", npcs)
        val marks = mapMarks(w, JSONObject()) + MapMark(mx + 900f, my - 1400f, 3, "Gizemli Ağaç")
        paparazzi.snapshot { WorldMapView(img, null, w, mx, my, 3, marks, {}) }
    }

    /** V8: keşfedilen devlet üsleri (devlet / başka klan / kendi klanın) */
    @Test
    fun worldMapBases() {
        val bmp: android.graphics.Bitmap = android.graphics.BitmapFactory.decodeStream(javaClass.getResourceAsStream("/Map.png"))
        val img = bmp.copy(android.graphics.Bitmap.Config.ARGB_8888, false).asImageBitmap()
        val w = sample("world")
        val b = sample("bases").getJSONArray("bases").getJSONObject(1)
        val all = org.json.JSONObject().put("bases", org.json.JSONArray().apply {
            for (i in 0 until 50) put(org.json.JSONObject(sample("bases").getJSONArray("bases").getJSONObject(i).toString()).put("found", true))
        })
        paparazzi.snapshot {
            WorldMapView(img, null, w, b.getDouble("x").toFloat(), b.getDouble("y").toFloat(), 30, mapMarks(w, JSONObject()) + baseMarks(all), {}, baseMarks(all).firstOrNull { it.icon == "map_war" })
        }
    }

    @Test
    fun npcDialog() {
        val d = sample("talk")
        // son satır + seçenekler görünsün diye tek satırlık örnek
        d.put("lines", org.json.JSONArray().put(d.getJSONArray("lines").getString(0)))
        paparazzi.snapshot {
            androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.background(androidx.compose.ui.graphics.Color(0xFF3A5A2A))) {
                NpcDialogView(d, {}, {}, instant = true)
            }
        }
    }

    @Test
    fun questsScreen() {
        val q = sample("quests")
        paparazzi.snapshot {
            androidx.compose.foundation.layout.Box {
                QuestsView(q) {}
                QuestTracker(q.getJSONArray("story"), androidx.compose.ui.Modifier.padding(start = 300.dp, top = 300.dp)) {}
            }
        }
    }

    @Test
    fun kitScreen() {
        paparazzi.snapshot {
            ScreenFrame("ÜRETİM", "craft", {}, right = { Chip("coin", "1.250", Pal.Gold) }) {
                Tabs(listOf("shop" to "satın al", "coin" to "sat", "gem" to "elmas"), 0) {}
                androidx.compose.foundation.layout.Spacer(androidx.compose.ui.Modifier.height(8.dp))
                androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
                    Panel(androidx.compose.ui.Modifier.width(360.dp)) {
                        SectionTitle("Malzemeler")
                        T("Kumaş ve bant ile bandaj yapılır.", 14.sp, maxLines = 2)
                        Bar(0.6f, Pal.Green, androidx.compose.ui.Modifier.fillMaxWidth(), 14.dp, "3 / 5")
                        androidx.compose.foundation.layout.Row { ItemSlot("bandage", 3, 0, 56.dp); ItemSlot(null, 0, 0, 56.dp, label = "Boş") }
                    }
                    androidx.compose.foundation.layout.Column {
                        GButton("ÜRET", tone = Tone.Green, icon = "craft") {}
                        GButton("×5", tone = Tone.Blue) {}
                        GButton("Kilitli", enabled = false) {}
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------- sıralama + profil
    private fun fakePhoto(): String {
        val img = android.graphics.Bitmap.createBitmap(96, 96, android.graphics.Bitmap.Config.ARGB_8888)
        for (y in 0 until 96) for (x in 0 until 96) img.setPixel(x, y, (0xFF shl 24) or ((x * 2) shl 16) or ((y * 2) shl 8) or 120)
        val bo = java.io.ByteArrayOutputStream(); img.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, bo)
        return java.util.Base64.getEncoder().encodeToString(bo.toByteArray())
    }

    private fun title(k: String, r: Int) = JSONObject().put("kind", k).put("rank", r).put("name", (BOARD_CATS.first { it.kind == k }.title) + " #" + r)

    @Test
    fun leaderboard() {
        val names = listOf("Karanlık", "Bozkurt", "Gölge", "Yılmaz", "ZeroOne", "Kaan", "Ateş", "Demir", "Fırtına", "Ayaz")
        val rows = org.json.JSONArray()
        names.forEachIndexed { i, n ->
            rows.put(JSONObject().put("rank", i + 1).put("id", 100 + i).put("name", n).put("avatar", i % 6).put("frame", listOf("gold", "silver", "bronze", "", "vip")[i % 5])
                .put("photo", if (i == 1) fakePhoto() else "").put("v", 52000L - i * 4100).put("clan", if (i % 3 == 0) "KRT" else "")
                .put("title", if (i < 5) title("kills", i + 1) else JSONObject.NULL).put("banned", i == 6).put("vip", i == 0))
        }
        paparazzi.snapshot { SceneBackground("bg_craft", null, dim = 0.3f) { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize()) { BoardDialog({}, rows) } } }
    }

    /** Klan seviye armaları 1-9: kalkan her seviyede aynı boyda, rakam ortada */
    @Test
    fun clanEmblems() {
        paparazzi.snapshot {
            androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.background(androidx.compose.ui.graphics.Color(0xFF2B2B26)).padding(16.dp)) {
                for (s in listOf(42, 72)) androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    for (l in 1..9) { ClanEmblem(l, if (l <= 3) l else 0, s.dp); androidx.compose.foundation.layout.Spacer(androidx.compose.ui.Modifier.width(6.dp)) }
                }
                androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    for (r in 1..8) { RankMedal(r, if (r <= 3) 44.dp else 36.dp); androidx.compose.foundation.layout.Spacer(androidx.compose.ui.Modifier.width(10.dp)) }
                }
            }
        }
    }

    /** 4.-10. sıralar (unvan rozetleri satırdan taşmamalı) */
    @Test
    fun leaderboardLower() {
        val names = listOf("Yılmaz", "ZeroOne", "Kaan", "Ateş", "Demir", "Fırtına", "Ayaz")
        val rows = org.json.JSONArray()
        names.forEachIndexed { k, n ->
            val i = k + 3
            rows.put(JSONObject().put("rank", i + 1).put("id", 100 + i).put("name", n).put("avatar", i % 6).put("frame", "")
                .put("photo", "").put("v", 52000L - i * 4100).put("clan", if (i % 3 == 0) "KRT" else "")
                .put("title", title("kills", i + 1)).put("banned", false).put("vip", false))
        }
        paparazzi.snapshot { SceneBackground("bg_craft", null, dim = 0.3f) { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize()) { BoardDialog({}, rows) } } }
    }

    @Test
    fun playerProfile() {
        val p = JSONObject().put("id", 1234567).put("name", "Karanlık").put("avatar", 0).put("frame", "gold").put("photo", fakePhoto()).put("vip", true)
            .put("level", 37).put("kills", 52310).put("hours", 214).put("online", true).put("title", title("kills", 1))
            .put("titles", org.json.JSONArray().put(title("kills", 1)).put(title("pvp", 3)).put(title("time", 7)))
            .put("stats", JSONObject().put("titan", 41).put("soldiers", 1820).put("bases", 12).put("dog", 3400).put("crafted", 980))
            .put("clan", JSONObject().put("name", "KRT").put("rank_name", "Lider").put("title", "Efsanevi Klan"))
        paparazzi.snapshot { SceneBackground("bg_craft", null, dim = 0.3f) { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize()) { PlayerProfileView(p, "", false, {}, {}) {} } } }
    }

    @Test
    fun playerProfileBanned() {
        val p = JSONObject().put("id", 7654321).put("name", "Hileci").put("avatar", 3).put("frame", "").put("level", 12).put("kills", 900).put("hours", 8)
            .put("banned", true).put("stats", JSONObject())
        paparazzi.snapshot { SceneBackground("bg_craft", null, dim = 0.3f) { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize()) { PlayerProfileView(p, "", false, {}, {}) {} } } }
    }

    @Test
    fun profileEditorTitles() {
        val p = JSONObject().put("id", 1234567).put("name", "Karanlık").put("avatar", 0).put("frame", "gold").put("photo", fakePhoto()).put("level", 41).put("kills", 52310)
            .put("hours", 214).put("title", title("kills", 1)).put("titles", org.json.JSONArray().put(title("kills", 1)).put(title("pvp", 3)).put(title("time", 7)))
        paparazzi.snapshot { SceneBackground("bg_craft", null, dim = 0.3f) { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize()) { ProfileEditorView(p, {}, {}) { _, _ -> } } } }
    }

    @Test
    fun passRewards() {
        val now = 1_793_000_000_000L
        paparazzi.snapshot { PassView(sample("pass"), "Sezon 1: Kan Ve Pas", now + 6_480_000_000L, now, {}, {}, {}, { _, _, _ -> }) }
    }

    /** 2027'nin 12 aylık sezonu: renk, ödül ve kaplama her sezonda ayrı (örnekler dump_ui_samples'tan) */
    @Test
    fun passMonthly() {
        val now = 1_798_800_000_000L
        for (n in 2..13) {
            val d = javaClass.getResource("/pass_s$n.json")?.let { JSONObject(it.readText()) } ?: return
            paparazzi.snapshot("sezon$n") { PassView(d, "Sezon $n: ${d.optJSONObject("theme")?.optString("name")}", now + 1_480_000_000L, now, {}, {}, {}, { _, _, _ -> }) }
        }
        val d = JSONObject(javaClass.getResource("/pass_s2.json")!!.readText())
        paparazzi.snapshot("sezon2_gorevler") { PassView(d, "Sezon 2: Buz Kıran", now + 1_480_000_000L, now, {}, {}, {}, { _, _, _ -> }, startTab = 3) }
    }

    @Test
    fun passWeekly() {
        val now = 1_793_000_000_000L
        paparazzi.snapshot { PassView(sample("pass"), "Sezon 1: Kan Ve Pas", now + 6_480_000_000L, now, {}, {}, {}, { _, _, _ -> }, startTab = 2) }
    }

    @Test
    fun crateMain() {
        paparazzi.snapshot { CratePreview(sample("skins")) }
    }

    @Test
    fun crateReveal() {
        paparazzi.snapshot { CratePreview(sample("skins"), reveal = listOf("sk_frost", "medkit:5", "gold:1000", "potion_power:3", "vs_camo", "dark_crystal:2", "potion_heal:3", "chest_military:1", "titan_shard:2", "gold:1000")) }
    }

    @Test
    fun crateCollection() {
        paparazzi.snapshot { CratePreview(sample("skins"), tab = 1) }
    }

    @Test
    fun eventScreen() {
        val now = 1_793_000_000_000L
        val top = org.json.JSONArray()
        listOf("Karanlık", "Bozkurt", "Gölge", "Yılmaz", "ZeroOne", "Kaan", "Ateş", "Demir", "Fırtına", "Ayaz", "Toprak", "Bora").forEachIndexed { i, n ->
            top.put(JSONObject().put("name", n).put("id", 100 + i).put("score", 18450L - i * 1230))
        }
        val b = JSONObject().put("active", true).put("kind", "blood_moon").put("title", "Kan Ayı").put("ends", now + 9 * 86_400_000L + 4 * 3_600_000L)
            .put("my_score", 7390).put("my_rank", 23).put("top", top)
        paparazzi.snapshot { EventView(b, "", now, {}) }
    }

    /** etkinlik yokken: sıradaki etkinliğin geri sayımı (yılın 4 etkinliği) */
    @Test
    fun eventNext() {
        val now = 1_798_800_000_000L
        for ((k, t) in listOf("base_storm" to "Üs Fırtınası", "pack_leader" to "Sürü Lideri", "titan_hunt" to "Titan Avı", "blood_moon" to "Kan Ayı")) {
            val n = JSONObject().put("active", false).put("next_kind", k).put("next_title", t).put("next_starts", now + 6 * 86_400_000L + 5 * 3_600_000L)
            paparazzi.snapshot(k) { EventView(JSONObject().put("active", false), "", now, {}, n) }
        }
    }

    @Test
    fun framesAndAvatars() {
        paparazzi.snapshot {
            androidx.compose.foundation.layout.Column(
                androidx.compose.ui.Modifier.background(androidx.compose.ui.graphics.Color(0xFF1E1D19)).padding(18.dp),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(14.dp),
            ) {
                for (row in FRAMES.chunked(6)) androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(28.dp)) {
                    row.forEach { f -> ProfileAvatar(listOf(1, 2, 3, 4, 5, 16)[FRAMES.indexOf(f) % 6], f.id, 84.dp) }
                }
                androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(14.dp)) {
                    for (a in listOf(1, 2, 3, 4, 5, 16)) ProfileAvatar(a, "", 64.dp)
                }
            }
        }
    }

    @Test
    fun framesLarge() {
        paparazzi.snapshot {
            androidx.compose.foundation.layout.Row(
                androidx.compose.ui.Modifier.background(androidx.compose.ui.graphics.Color(0xFF1E1D19)).padding(40.dp),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(60.dp),
            ) {
                ProfileAvatar(16, "blood", 220.dp)
                ProfileAvatar(4, "lv50", 220.dp)
                ProfileAvatar(5, "season1", 220.dp)
            }
        }
    }

    @Test
    fun playerMenu() {
        paparazzi.snapshot {
            androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF3A4A2A))) {
                PlayerMenu("a42", "Bozkurt", {}, {}, {})
            }
        }
    }

    // ---- V16 kodla çizilen canlı sahneler
    private fun scene(kind: SceneKind, t: Float) = paparazzi.snapshot {
        LiveScene(kind, still = t) {
            androidx.compose.foundation.layout.Column(
                androidx.compose.ui.Modifier.align(androidx.compose.ui.Alignment.CenterStart).padding(start = 54.dp),
            ) { CodeLogo(150.dp) }
        }
    }
    @Test fun liveSceneLobby() = scene(SceneKind.LOBBY, 7.3f)
    @Test fun liveSceneLobbyLater() = scene(SceneKind.LOBBY, 41.9f)
    @Test fun liveSceneEmber() = scene(SceneKind.EMBER, 12.1f)
    @Test fun liveSceneIce() = scene(SceneKind.ICE, 20.5f)
    @Test fun liveSceneVault() = scene(SceneKind.VAULT, 5.2f)

    /** Gerçek lobi ekranı (canlı sahne + logo + oyuncu kartı) */
    @Test fun lobbyScreenLive() {
        org.junit.Assume.assumeTrue("libzenvex.so yok", runCatching { com.zenvex.online.game.Native.toString().isNotEmpty() }.getOrDefault(false))
        com.zenvex.online.ui.Demo.on = true
        com.zenvex.online.game.GameSession.initPreview(paparazzi.context)
        com.zenvex.online.game.Account.previewLogin(1234567L)
        paparazzi.snapshot { LobbyScreen({}, 0) }
    }
}
