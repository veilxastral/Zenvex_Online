package com.zenvex.online.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import com.zenvex.online.game.Account
import com.zenvex.online.game.GameSession
import com.zenvex.online.game.I18n
import com.zenvex.online.game.LocalServer
import com.zenvex.online.game.Mode
import org.json.JSONObject
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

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
        org.junit.Assume.assumeTrue("libzenvex.so yok", runCatching { com.zenvex.online.game.Native.hashCode(); true }.getOrDefault(false))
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
