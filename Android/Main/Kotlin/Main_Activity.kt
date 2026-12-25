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
import com.zenvex.online.ui.Pal
import com.zenvex.online.ui.Screen
import com.zenvex.online.ui.SettingsScreen
import com.zenvex.online.ui.SplashScreen
import com.zenvex.online.ui.ToastHost
import com.zenvex.online.ui.Toaster

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        hideBars()
        // Android 7-10: klavye kapanınca sistem çubukları kendiliğinden gizlenmiyor, oyunun üstünde kalıyordu
        if (Build.VERSION.SDK_INT < 30) @Suppress("DEPRECATION") window.decorView.setOnSystemUiVisibilityChangeListener { v ->
            if (v and android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION == 0) window.decorView.postDelayed(::hideBarsAfterKeyboard, 600)
        }
        // otomatik gösterim yalnız hata ayıklama sürümünde (yayın sürümünde çevrimdışı oynamaya kapı açmasın);
        // GameSession.init'ten önce: gösterim komutları (hile) yalnız bu bayrakla açılır
        com.zenvex.online.ui.Demo.on = BuildConfig.DEBUG && intent?.getBooleanExtra("demo", false) == true
        if (com.zenvex.online.ui.Demo.on) com.zenvex.online.ui.Demo.prepare(this)
        com.zenvex.online.game.Integrity.check(this)
        Settings.load(this)
        com.zenvex.online.game.Thermal.init(this)
        com.zenvex.online.game.Legal.init(this)
        Account.init(this)
        if (com.zenvex.online.ui.Demo.on) com.zenvex.online.ui.Demo.login()
        if (Account.loggedIn) quiet { com.zenvex.online.game.Notifier.schedule(this) }
        GameSession.init(this)
        // 3B karakter/silah/araç modelleri arka planda yüklenir (oyuna girene dek hazır)
        com.zenvex.online.game.Model3D.init(this)
        Audio.init(this)
        if (com.zenvex.online.ui.Demo.on) intent?.getStringExtra("lang")?.let { com.zenvex.online.game.I18n.load(this, it) }

        setContent {
            // Kısayol (yalnız hata ayıklama sürümü): adb shell am start -n com.zenvex.online/.MainActivity --es screen Lobby
            val start = intent?.getStringExtra("screen")?.takeIf { BuildConfig.DEBUG }
                ?.let { n -> Screen.entries.firstOrNull { it.name == n && it != Screen.Game } } ?: Screen.Splash
            var screen by remember { mutableStateOf(start) }
            var settingsFrom by remember { mutableStateOf(Screen.Lobby) }
            var epoch by remember { mutableIntStateOf(0) }
            val go: (Screen) -> Unit = {
                if (it == Screen.Settings) settingsFrom = screen
                if (it == Screen.Lobby) epoch++
                screen = it
            }
            LaunchedEffect(screen) { Audio.music(if (screen == Screen.Game) "game" else "lobby") }
            BackHandler(enabled = screen == Screen.Settings) { go(settingsFrom) }
            Box(Modifier.fillMaxSize().background(Pal.Bg)) {
                val reset = {
                    GameSession.resetSave()
                    Toaster.show(if (com.zenvex.online.game.Mode.online) "Bu sunucudaki ilerleme silindi." else "İlerleme silindi, baştan başlıyorsun.", false); go(Screen.Lobby)
                }
                AnimatedContent(screen, transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(200)) }, label = "screen") { s ->
                    when (s) {
                        // ilk açılış: önce dil (cihaz dili seçili gelir), sonra doğrudan lobi ve giriş
                        Screen.Splash -> SplashScreen { screen = Screen.Lobby }
                        Screen.Lobby -> LobbyScreen(go, epoch)
                        Screen.Settings -> SettingsScreen(back = { go(settingsFrom) }, onReset = reset)
                        Screen.Loading -> LoadingScreen(back = { go(Screen.Lobby) }) { screen = Screen.Game }
                        Screen.Game -> GameScreen(toLobby = { go(Screen.Lobby) })
                    }
                }
                com.zenvex.online.ui.GateHost()
                com.zenvex.online.ui.LegalHost()
                ToastHost()
            }
        }
        com.zenvex.online.game.Deneme.basla(this) // yalnız deneme derlemesinde iş yapar
    }

    /** Sistem belleği azalınca: görünmeyen yaratık sayfaları ve 3B kare önbelleği boşaltılır (1 GB cihazlarda öldürülmeyelim) */
    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            quiet { com.zenvex.online.game.Atlas.get(this).trim(if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) 0L else 10_000L) }
            com.zenvex.online.game.Model3D.dropCache()
            com.zenvex.online.ui.SpriteCache.clear()
        }
    }

    override fun onPause() {
        super.onPause()
        com.zenvex.online.game.Frames.pause()
        com.zenvex.online.game.Notifier.foreground = false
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
        if (com.zenvex.online.game.Mode.online) com.zenvex.online.game.Store.attach(this)
        com.zenvex.online.game.Notifier.foreground = true
        Audio.resumeMusic()
    }
}
