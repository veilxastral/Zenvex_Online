package com.zenvex.online.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.ScreenOrientation
import com.zenvex.online.game.Account
import com.zenvex.online.game.GameSession
import com.zenvex.online.game.I18n
import com.zenvex.online.game.Native
import com.zenvex.online.game.Online
import com.zenvex.online.net.Supa
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assume
import org.junit.Before
import org.junit.Rule
import org.junit.Test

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
        Assume.assumeTrue("libzenvex.so yok", runCatching { Native.hashCode(); true }.getOrDefault(false))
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
