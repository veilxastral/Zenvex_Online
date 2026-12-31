package com.zenvex.online

import com.zenvex.online.game.quiet
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.zenvex.online.game.Account
import com.zenvex.online.game.Audio
import com.zenvex.online.game.GameSession
import com.zenvex.online.game.Settings
import com.zenvex.online.ui.GameScreen
import com.zenvex.online.ui.LoadingScreen
import com.zenvex.online.ui.LobbyScreen
import com.zenvex.online.ui.Motion.rememberTouch
import com.zenvex.online.ui.Pal
import com.zenvex.online.ui.Screen
import com.zenvex.online.ui.SettingsScreen
import com.zenvex.online.ui.SplashScreen
import com.zenvex.online.ui.ToastHost
import com.zenvex.online.ui.Toaster

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Arapça telefonda da sayılar her yerde aynı rakamlarla yazılır
        val format = java.util.Locale.Category.FORMAT
        try {
            java.util.Locale.setDefault(format, java.util.Locale.Builder().setLocale(java.util.Locale.getDefault(format)).setUnicodeLocaleKeyword("nu", "latn").build())
        } catch (_: java.util.IllformedLocaleException) {}
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        hideBars()
        // Android 7-10: klavye kapanınca sistem çubukları kendiliğinden gizlenmiyor, oyunun üstünde kalıyordu
        if (Build.VERSION.SDK_INT < 30) @Suppress("DEPRECATION") window.decorView.setOnSystemUiVisibilityChangeListener { v ->
            if (v and android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION == 0) window.decorView.postDelayed(::hideBarsAfterKeyboard, 600)
        }
        com.zenvex.online.game.Closing.init(this)
        com.zenvex.online.game.Integrity.check(this)
        Settings.load(this)
        com.zenvex.online.game.Thermal.init(this)
        com.zenvex.online.game.Legal.init(this)
        Account.init(this)
        if (Account.loggedIn) quiet { com.zenvex.online.game.Notifier.schedule(this) }
        GameSession.init(this)
        com.zenvex.online.game.Figures.init(this)
        Audio.init(this)

        setContent {
            var screen by remember { mutableStateOf(Screen.Splash) }
            var settingsFrom by remember { mutableStateOf(Screen.Lobby) }
            var epoch by remember { mutableIntStateOf(0) }
            val ctx = androidx.compose.ui.platform.LocalContext.current
            LaunchedEffect(screen) {
                val closing = com.zenvex.online.game.Closing
                if (screen == Screen.Loading && closing.entering()) {
                    Settings.save(ctx, Settings.current.withPreset(0))
                    Toaster.warn("Oyun iki kez kapandığı için grafik düşük ayarda açılıyor. Ayarlar'dan yeniden yükseltebilirsin.")
                } else if (screen == Screen.Lobby) {
                    closing.settled()
                    if (closing.seen()) Toaster.warn("Oyun son seferinde kendiliğinden kapandı. Nedenini Ayarlar > Performans'tan kopyalayıp gönderebilirsin.")
                }
            }
            val go: (Screen) -> Unit = {
                if (it == Screen.Settings) settingsFrom = screen
                if (it == Screen.Lobby) epoch++
                screen = it
            }
            val world = remember { com.zenvex.online.ui.LiveWorld() }
            LaunchedEffect(screen) { Audio.music(if (screen == Screen.Game) "game" else "lobby") }
            BackHandler(enabled = screen == Screen.Settings) { go(settingsFrom) }
            // Rahatlık > Yazı Boyutu: bütün ekranların yazısı birlikte büyür
            val base = androidx.compose.ui.platform.LocalDensity.current
            val grow = when (Settings.shown.value.textSize) { 0 -> 1f; 1 -> 1.12f; else -> 1.25f }
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(base.density, base.fontScale * grow)) {
            Box(Modifier.fillMaxSize().rememberTouch().background(Pal.Bg)) {
                val reset = {
                    GameSession.resetSave()
                    Toaster.show(if (com.zenvex.online.game.Mode.online) "Bu sunucudaki ilerleme silindi." else "İlerleme silindi, baştan başlıyorsun.", false); go(Screen.Lobby)
                }
                com.zenvex.online.ui.WorldHost(world, screen)
                AnimatedContent(screen, transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(200)) }, label = "screen") { s ->
                    when (s) {
                        // ilk açılış: stüdyo kartından doğrudan açılış gecesine; sonraki girişlerde lobi
                        Screen.Splash -> SplashScreen { screen = if (com.zenvex.online.ui.openingDue) Screen.Loading else Screen.Lobby }
                        Screen.Lobby -> LobbyScreen(go, epoch, world)
                        Screen.Settings -> SettingsScreen(back = { go(settingsFrom) }, onReset = reset)
                        Screen.Loading -> LoadingScreen(world, back = { go(Screen.Lobby) }) { screen = Screen.Game }
                        Screen.Game -> GameScreen(world) { go(Screen.Lobby) }
                    }
                }
                com.zenvex.online.ui.GateHost()
                com.zenvex.online.ui.LegalHost()
                ToastHost()
            }
            }
        }
    }

    /** Sistem belleği azalınca: görünmeyen yaratık sayfaları ve çizim sayfaları boşaltılır (1 GB cihazlarda öldürülmeyelim) */
    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            val idle = if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) 0L else 10_000L
            com.zenvex.online.game.Figures.trim(idle)
            com.zenvex.online.ui.SpriteCache.clear()
        }
    }

    override fun onPause() {
        super.onPause()
        window.decorView.removeCallbacks(surfaceCheck)
        if (asked) { asked = false; window.removeOnFrameMetricsAvailableListener(frameSeen) }
        com.zenvex.online.game.Frames.pause()
        com.zenvex.online.game.Notifier.foreground = false
        com.zenvex.online.game.Closing.settled()
        GameSession.save(cloud = true)
        GameSession.flush()
        Audio.pauseMusic()
    }

    /** Durum ve gezinme çubukları gizli (kenardan kaydırınca geçici görünür) */
    private fun hideBars() = WindowInsetsControllerCompat(window, window.decorView).run {
        systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        hide(WindowInsetsCompat.Type.systemBars())
    }

    private fun hideBarsAfterKeyboard() {
        val open = androidx.core.view.ViewCompat.getRootWindowInsets(window.decorView)?.isVisible(WindowInsetsCompat.Type.ime()) == true
        if (open) window.decorView.postDelayed(::hideBarsAfterKeyboard, 600) else hideBars()
    }

    /** Ana ekrandan, bildirimden ya da izin penceresinden dönünce sistem çubukları oyunun üstünde kalmasın */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideBars()
    }

    override fun onStop() {
        super.onStop()
        com.zenvex.online.game.Session.onBackground()
        com.zenvex.online.ui.Gate.onBackground()
    }

    override fun onStart() {
        super.onStart()
        com.zenvex.online.game.Session.onForeground()
        com.zenvex.online.ui.Gate.onForeground()
        com.zenvex.online.game.Online.onForeground()
    }

    override fun onResume() {
        super.onResume()
        com.zenvex.online.game.Frames.resume()
        com.zenvex.online.game.Notifier.foreground = true
        Audio.resumeMusic()
        if (Build.VERSION.SDK_INT == 29) window.decorView.postDelayed(surfaceCheck, 6000)
    }

    /**
     * Android 10 yoğun anda pencerenin çizim yüzeyini düşürüp geri vermeyebiliyor: oyun ve dokunma sürer, arayüz son karede donuk kalır.
     * On saniyede bir tek kare istenir; dörder saniyelik üst üste iki istek de ekrana çıkmazsa yüzey yeniden açtırılır (ana ekrana gidip dönmek gibi).
     */
    private var painted = true
    private var asked = false
    private var missed = 0
    private var reopened = 0
    private var healthy = 0
    private val frameSeen = android.view.Window.OnFrameMetricsAvailableListener { _, _, _ -> painted = true }
    private val surfaceCheck = object : Runnable {
        override fun run() {
            val root = window.decorView
            if (!asked) {
                painted = false
                window.addOnFrameMetricsAvailableListener(frameSeen, root.handler)
                root.invalidate()
            } else {
                window.removeOnFrameMetricsAvailableListener(frameSeen)
                missed = if (painted || !root.hasWindowFocus()) 0 else missed + 1
                healthy = if (painted) healthy + 1 else 0
                if (healthy > 5) reopened = 0   // donuk yüzey de iki üç kare alır: ancak bir dakika sağlıklı çizince iyileşmiş sayılır
            }
            asked = !asked
            if (missed >= 2) {
                missed = 0
                android.util.Log.w("zenvex", "arayüzün yüzeyi yeniden açılıyor")
                root.visibility = android.view.View.INVISIBLE
                // kısa gizlemede sistem eski yüzeyi bırakmadan geri alabilir: işe yaramadıkça gizleme uzar (150, 600, 2400 ms)
                root.postDelayed({ root.visibility = android.view.View.VISIBLE }, 150L shl reopened * 2)
                reopened = (reopened + 1).coerceAtMost(2)
            }
            root.postDelayed(this, if (asked) 4000 else if (missed > 0) 100 else 6000)
        }
    }
}
