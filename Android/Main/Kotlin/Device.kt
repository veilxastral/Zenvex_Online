package com.zenvex.online.game

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import android.os.Build
import android.os.Debug
import android.os.PowerManager
import android.provider.Settings as SystemSettings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.zenvex.online.MainActivity
import com.zenvex.online.R
import com.zenvex.online.net.Backend
import com.zenvex.online.ui.titleTr
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit
import org.json.JSONObject

/** Başarısız olması oyunu etkilemeyen iş: hata yutulur, sonuç beklenmez */
inline fun quiet(block: () -> Unit) { try { block() } catch (_: Throwable) { } }

/** Oyuncunun yerini ve boyunu değiştirebildiği tuşlar */
private val MOVABLE = setOf("move", "attack", "roll")

/** Tuşun yeri: ekranın enine ve boyuna oranla kayma, boy çarpanı */
data class Place(val x: Float, val y: Float, val size: Float) { companion object { val HOME = Place(0f, 0f, 1f) } }

/** Tüm ayarlar. SharedPreferences'ta saklanır, oyun ekranı her karede okur. */
data class Settings(
    // Grafik
    val preset: Int = 2, // 0 Düşük, 1 Orta, 2 Yüksek, 3 Ultra, 4 Özel
    val fpsLimit: Int = 60,
    val zoom: Int = 1, // 0 Yakın, 1 Normal, 2 Uzak
    val vegetation: Int = 2, // 0 düşük, 1 orta, 2 yüksek
    val wind: Boolean = true,
    val shadows: Boolean = true,
    val particles: Boolean = true,
    /** efekt yoğunluğu: 0 düşük, 1 orta, 2 yüksek, 3 ultra (parçacık sayısı, ışık halesi, aura ayrıntısı) */
    val fx: Int = 2,
    /** çizim çözünürlüğü: 0 %67, 1 %80, 2 %100 (yüzey gerçekten küçülür, GPU dolgu maliyeti düşer) */
    val resolution: Int = 2,
    val treeFade: Boolean = true,
    val screenShake: Float = 0.7f,
    // Rahatlık: parlamalar kısılır, pencereler kaymadan belirir, yazılar büyür, gece aydınlanır
    val reduceFlash: Boolean = false,
    val reduceMotion: Boolean = false,
    val textSize: Int = 0, // 0 normal, 1 büyük, 2 çok büyük
    val nightLight: Float = 0f,
    val damageNumbers: Boolean = true,
    val showFps: Boolean = false,
    val showPing: Boolean = true,
    /** oyuncuların (kendin dahil) başındaki unvanları gizle */
    val hideTitles: Boolean = false,
    /** oyun içi tam ekran pencerelerin (çanta, üretim...) arkasında oyun görünsün mü */
    val uiTransparent: Boolean = false,
    val batterySaver: Boolean = false,
    // Kontrol & hassasiyet
    val moveDynamic: Boolean = true,
    val moveSensitivity: Float = 1.0f,
    val moveDeadZone: Float = 0.12f,
    val runThreshold: Float = 0.6f,
    val attackSensitivity: Float = 1.0f,
    val attackDeadZone: Float = 0.2f,
    val joystickSize: Float = 1.0f,
    val joystickOpacity: Float = 0.6f,
    val haptics: Int = 1, // 0 kapalı, 1 hafif, 2 güçlü
    val leftHanded: Boolean = false,
    /** oyuncunun yerini ya da boyunu değiştirdiği gösterge parçaları ("ad:x:y:boy", ekrana oranla) */
    val layout: String = "",
    // Ses
    val master: Float = 0.8f,
    val music: Float = 0.6f,
    val sfx: Float = 0.8f,
    val ambient: Float = 0.6f,
    val uiSound: Float = 0.7f,
    val speech: Float = 1f,
    // Oyun
    val language: String = "tr",
    /** konuşmaların dili; boşsa telefonun dili (Voices.chosen) */
    val voice: String = "",
    /** ilk girişte gösterilen numaralı kontrol rehberi (gösterilince ya da kapatılınca false) */
    val controlsGuide: Boolean = true,
) {
    /** yüzey yönüyle ışıklanma: taşın, çatının ve ağacın kabarık görünmesi (yüksek ayarda) */
    val relief: Boolean get() = fx >= 2 && !batterySaver
    val vegetationDensity: Float get() = when (vegetation) { 0 -> 0.3f; 1 -> 0.6f; else -> 1f }
    /** parçacık ve efekt çarpanı (yeni parçacık sayısı, tavan) */
    val fxScale: Float get() = if (!particles) 0f else Thermal.fxK * when (fx) { 0 -> 0.3f; 1 -> 0.6f; 2 -> 1f; else -> 1.35f }
    val renderScale: Float get() = when (resolution) { 0 -> 0.67f; 1 -> 0.8f; else -> 1f }
    val effectiveFps: Int get() = (if (batterySaver) 30 else fpsLimit).let { f -> Thermal.fpsCap.let { c -> if (c > 0) minOf(f, c) else f } }

    private val moved: Map<String, Place> by lazy {
        layout.split(';').mapNotNull { s ->
            val p = s.split(':'); val n = p.drop(1).mapNotNull { it.toFloatOrNull() }
            if (n.size == 3 && p[0] in MOVABLE) p[0] to Place(n[0], n[1], n[2]) else null
        }.toMap()
    }
    /** Taşınabilen tuşun kendi yerinden kayması ve boyu */
    fun place(part: String): Place = moved[part] ?: Place.HOME
    fun withPlace(part: String, p: Place): Settings =
        copy(layout = (moved + (part to p)).filterValues { it != Place.HOME }.entries.joinToString(";") { (k, v) -> "$k:${v.x}:${v.y}:${v.size}" })

    fun withPreset(p: Int): Settings = when (p) {
        0 -> copy(preset = 0, vegetation = 0, wind = false, shadows = false, particles = true, fx = 0, resolution = 0, fpsLimit = 30)
        1 -> copy(preset = 1, vegetation = 1, wind = true, shadows = true, particles = true, fx = 1, resolution = 1, fpsLimit = 60)
        2 -> copy(preset = 2, vegetation = 2, wind = true, shadows = true, particles = true, fx = 2, resolution = 2, fpsLimit = 60)
        3 -> copy(preset = 3, vegetation = 2, wind = true, shadows = true, particles = true, fx = 3, resolution = 2, fpsLimit = 120)
        else -> copy(preset = 4)
    }

    companion object {
        @Volatile var current = Settings()
            private set(v) { field = v; shown.value = v }
        /** arayüzün izlediği aynı ayarlar */
        val shown = androidx.compose.runtime.mutableStateOf(Settings())

        /** Kaydetmeden gösterir (düğme yerleşimi sürüklenirken) */
        fun preview(s: Settings) { current = s }

        fun load(ctx: Context) {
            val p = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)
            // ilk kurulumda düşük bellekli cihaz (1-2 GB) "Orta" ön ayarla başlar (2× kenar yumuşatma, %80 çözünürlük): akıcı
            // ve serin kalır; oyuncu Ayarlar'dan yükseltebilir. Kayıtlı ayarı olan ve güçlü cihazlarda değişiklik yok.
            val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
            val low = am?.isLowRamDevice == true || (am?.memoryClass ?: 256) < 192
            val d = if (!p.contains("preset") && low) Settings().withPreset(1) else Settings()
            current = Settings(
                preset = p.getInt("preset", d.preset),
                fpsLimit = p.getInt("fpsLimit", d.fpsLimit),
                zoom = p.getInt("zoom", d.zoom),
                vegetation = p.getInt("vegetation", d.vegetation),
                wind = p.getBoolean("wind", d.wind),
                shadows = p.getBoolean("shadows", d.shadows),
                particles = p.getBoolean("particles", d.particles),
                fx = p.getInt("fx", d.fx),
                resolution = p.getInt("resolution", d.resolution),
                treeFade = p.getBoolean("treeFade", d.treeFade),
                screenShake = p.getFloat("screenShake", d.screenShake),
                reduceFlash = p.getBoolean("reduceFlash", d.reduceFlash),
                reduceMotion = p.getBoolean("reduceMotion", d.reduceMotion),
                textSize = p.getInt("textSize", d.textSize),
                nightLight = p.getFloat("nightLight", d.nightLight),
                damageNumbers = p.getBoolean("damageNumbers", d.damageNumbers),
                showFps = p.getBoolean("showFps", d.showFps),
                showPing = p.getBoolean("showPing", d.showPing),
                hideTitles = p.getBoolean("hideTitles", d.hideTitles),
                uiTransparent = p.getBoolean("uiTransparent", d.uiTransparent),
                batterySaver = p.getBoolean("batterySaver", d.batterySaver),
                moveDynamic = p.getBoolean("moveDynamic", d.moveDynamic),
                moveSensitivity = p.getFloat("moveSensitivity", d.moveSensitivity),
                moveDeadZone = p.getFloat("moveDeadZone", d.moveDeadZone),
                runThreshold = p.getFloat("runThreshold", d.runThreshold),
                attackSensitivity = p.getFloat("attackSensitivity", d.attackSensitivity),
                attackDeadZone = p.getFloat("attackDeadZone", d.attackDeadZone),
                joystickSize = p.getFloat("joystickSize", d.joystickSize),
                joystickOpacity = p.getFloat("joystickOpacity", d.joystickOpacity),
                haptics = p.getInt("haptics", d.haptics),
                leftHanded = p.getBoolean("leftHanded", d.leftHanded),
                layout = p.getString("layout", null) ?: "",
                master = p.getFloat("master", d.master),
                music = p.getFloat("music", d.music),
                sfx = p.getFloat("sfx", d.sfx),
                ambient = p.getFloat("ambient", d.ambient),
                uiSound = p.getFloat("uiSound", d.uiSound), speech = p.getFloat("speech", d.speech), voice = p.getString("voice", d.voice) ?: d.voice,
                // oyuncu Ayarlar'dan dil seçmediyse her açılışta cihaz dili (destekleniyorsa; yoksa İngilizce)
                controlsGuide = p.getBoolean("controlsGuide", d.controlsGuide),
                language = (if (p.getBoolean("langChosen", false)) p.getString("language", null) else null) ?: I18n.deviceDefault(),
            )
            I18n.load(ctx, current.language)
            com.zenvex.online.game.Voices.load(ctx)
        }

        /** Dil ekranı yok: oyun cihaz dilini kullanır; oyuncu Ayarlar'dan dil değiştirince bu işaretlenir ve o dil kalır */
        fun markLanguageChosen(ctx: Context) {
            ctx.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().putBoolean("langChosen", true).apply()
        }

        fun save(ctx: Context, s: Settings) {
            current = s
            ctx.getSharedPreferences("settings", Context.MODE_PRIVATE).edit()
                .putInt("preset", s.preset).putInt("fpsLimit", s.fpsLimit).putInt("zoom", s.zoom)
                .putInt("vegetation", s.vegetation).putBoolean("wind", s.wind)
                .putBoolean("shadows", s.shadows).putBoolean("particles", s.particles).putInt("fx", s.fx).putInt("resolution", s.resolution)
                .putBoolean("treeFade", s.treeFade).putFloat("screenShake", s.screenShake)
                .putBoolean("reduceFlash", s.reduceFlash).putBoolean("reduceMotion", s.reduceMotion).putInt("textSize", s.textSize).putFloat("nightLight", s.nightLight)
                .putBoolean("damageNumbers", s.damageNumbers).putBoolean("showFps", s.showFps).putBoolean("showPing", s.showPing).putBoolean("hideTitles", s.hideTitles).putBoolean("uiTransparent", s.uiTransparent)
                .putBoolean("batterySaver", s.batterySaver).putBoolean("moveDynamic", s.moveDynamic)
                .putFloat("moveSensitivity", s.moveSensitivity).putFloat("moveDeadZone", s.moveDeadZone)
                .putFloat("runThreshold", s.runThreshold).putFloat("attackSensitivity", s.attackSensitivity)
                .putFloat("attackDeadZone", s.attackDeadZone).putFloat("joystickSize", s.joystickSize)
                .putFloat("joystickOpacity", s.joystickOpacity).putInt("haptics", s.haptics)
                .putBoolean("leftHanded", s.leftHanded).putString("layout", s.layout).putBoolean("controlsGuide", s.controlsGuide).putFloat("master", s.master)
                .putFloat("music", s.music).putFloat("sfx", s.sfx).putFloat("ambient", s.ambient)
                .putFloat("uiSound", s.uiSound).putFloat("speech", s.speech).putString("voice", s.voice).putString("language", s.language)
                .apply()
            Audio.updateVolume()
            if (s.language != I18n.lang) I18n.load(ctx, s.language)
            com.zenvex.online.game.Voices.load(ctx)
        }
    }
}

/** Ses efektleri (SoundPool) ve döngüsel müzik (MediaPlayer). */
object Audio {
    private var pool: SoundPool? = null
    private val ids = HashMap<String, Int>()
    private val loaded = HashSet<Int>()
    private var ctx: Context? = null
    private var player: MediaPlayer? = null
    private var current: String? = null

    enum class Bus { Sfx, Ui }

    fun init(c: Context) {
        if (pool != null) return
        ctx = c.applicationContext
        val p = SoundPool.Builder()
            .setMaxStreams(16)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            ).build()
        p.setOnLoadCompleteListener { _, id, status -> if (status == 0) synchronized(loaded) { loaded += id } }
        val am = c.assets
        for (f in am.list("Sounds").orEmpty()) {
            if (!f.endsWith(".wav") && !f.endsWith(".ogg")) continue
            quiet { am.openFd("Sounds/$f").use { fd -> ids[f.substringBeforeLast('.')] = p.load(fd, 1) } }
        }
        pool = p
    }

    /** volume: 0..1 ek çarpan (ör. uzaklık); pitch: 0.5..2 */
    private val lastPlay = HashMap<String, Long>()

    /**
     * Karışım tablosu: ses başına seviye (sesler farklı yükseklikte üretildi; burada dengelenir) ve öncelik
     * (0 arka plan: adım, inilti … 3 kritik: patlama, boss, seviye). 16 kanal dolunca SoundPool düşük öncelikliyi keser.
     */
    private class Mix(val gain: Float, val prio: Int, val jitter: Float)
    private val MIX = mapOf(
        "step0" to Mix(0.45f, 0, 0.08f), "step1" to Mix(0.45f, 0, 0.08f),
        "groan0" to Mix(0.55f, 0, 0.10f), "groan1" to Mix(0.55f, 0, 0.10f), "groan2" to Mix(0.55f, 0, 0.10f),
        "swing" to Mix(0.6f, 1, 0.08f), "hit" to Mix(0.8f, 1, 0.07f), "chop" to Mix(0.8f, 1, 0.06f), "zattack" to Mix(0.75f, 1, 0.08f),
        "zdeath" to Mix(0.8f, 1, 0.08f), "pickup" to Mix(0.6f, 1, 0.05f), "coin" to Mix(0.6f, 1, 0.06f), "drone" to Mix(0.5f, 0, 0.0f),
        "shot_pistol" to Mix(0.75f, 2, 0.04f), "shot_rifle" to Mix(0.7f, 2, 0.04f), "shot_sniper" to Mix(0.9f, 2, 0.02f),
        "reload" to Mix(0.75f, 2, 0.0f), "empty" to Mix(0.8f, 2, 0.0f), "hurt" to Mix(0.85f, 2, 0.05f), "car_hit" to Mix(0.8f, 2, 0.05f),
        "engine" to Mix(0.7f, 1, 0.0f), "crate" to Mix(0.8f, 1, 0.05f), "craft" to Mix(0.8f, 2, 0.0f), "heal" to Mix(0.75f, 2, 0.0f),
        "shield" to Mix(0.8f, 2, 0.0f), "toxic" to Mix(0.7f, 1, 0.05f), "treefall" to Mix(0.85f, 2, 0.0f), "rocket" to Mix(0.85f, 2, 0.03f),
        "explosion" to Mix(1.0f, 3, 0.05f), "thunder" to Mix(1.0f, 3, 0.0f), "boss" to Mix(1.0f, 3, 0.0f), "levelup" to Mix(0.9f, 3, 0.0f),
        "quest" to Mix(0.85f, 3, 0.0f), "rage" to Mix(0.9f, 3, 0.0f), "teleport" to Mix(0.85f, 3, 0.0f), "death" to Mix(1.0f, 3, 0.0f),
        "click" to Mix(0.7f, 3, 0.0f),
        // V22: silaha ve eşyaya göre sesler
        "swing_blade" to Mix(0.5f, 1, 0.08f), "swing_heavy" to Mix(0.65f, 1, 0.07f), "chainsaw" to Mix(0.3f, 1, 0.05f),
        "hit_blade" to Mix(0.75f, 1, 0.08f), "hit_heavy" to Mix(0.85f, 1, 0.07f), "mine" to Mix(0.75f, 1, 0.08f), "spirit" to Mix(0.55f, 1, 0.06f),
        "shot_uzi" to Mix(0.5f, 2, 0.05f), "drink" to Mix(0.7f, 2, 0.05f), "eat" to Mix(0.7f, 2, 0.05f), "bandage" to Mix(0.7f, 2, 0.05f),
        "fizz" to Mix(0.7f, 2, 0.04f), "cure" to Mix(0.6f, 2, 0.0f), "pour" to Mix(0.6f, 2, 0.04f), "equip" to Mix(0.55f, 3, 0.05f),
    )
    private val DEFAULT_MIX = Mix(0.8f, 1, 0.0f)
    /** son 120 ms'de çalınan ses sayısı (kalabalık çatışmada arka plan sesleri düşer, önemli sesler duyulur) */
    private val recent = ArrayDeque<Long>()
    private val rnd = java.util.Random()

    /** [side]: sesin geldiği yan (-1 sol, 1 sağ); toplam güç aynı kalır, yalnız kulaklar arasında bölünür */
    fun play(name: String, volume: Float = 1f, pitch: Float = 1f, bus: Bus = Bus.Sfx, side: Float = 0f) {
        val p = pool ?: return
        val id = ids[AssetName.of(name)] ?: return
        val mix = MIX[name] ?: DEFAULT_MIX
        // aynı ses 45 ms içinde tekrar çalınmaz (çok askerli çatışmada ses kanalı ve işlemci boğulmasın)
        val now = android.os.SystemClock.uptimeMillis()
        synchronized(lastPlay) {
            if (now - (lastPlay[name] ?: 0L) < 45) return
            while (recent.isNotEmpty() && now - recent.first() > 120) recent.removeFirst()
            // 120 ms'de 8'den çok ses: arka plan (adım, inilti) çalmaz; 12'den çok: yalnız önemli sesler
            if ((recent.size >= 8 && mix.prio == 0) || (recent.size >= 12 && mix.prio < 2)) return
            recent.addLast(now)
            lastPlay[name] = now
        }
        if (!synchronized(loaded) { id in loaded }) return
        val s = Settings.current
        val v = (s.master * (if (bus == Bus.Ui) s.uiSound else s.sfx) * volume * mix.gain).coerceIn(0f, 1f)
        if (v <= 0.01f) return
        // tekrarlayan seslerde küçük perde oynaması (aynı sesin makine gibi tekrarı yorar)
        val pj = if (mix.jitter > 0f) 1f + (rnd.nextFloat() * 2f - 1f) * mix.jitter else 1f
        p.play(id, v * ear(-side), v * ear(side), mix.prio, 0, (pitch * pj).coerceIn(0.5f, 2f))
        // büyük anlarda müzik kısa süre kısılır, sonra yumuşakça geri gelir
        if (bus == Bus.Sfx && mix.prio == 3 && name != "click") duck(if (name == "explosion" || name == "thunder") 0.45f else 0.6f, 1.6f)
    }

    /** Bir kulağa düşen pay: ortada 1, karşı yanda söner */
    fun ear(side: Float): Float = if (side >= 0f) 1f else kotlin.math.cos(-side.coerceAtLeast(-1f) * 1.5f)

    // ------------------------------------------------------------------ müzik kısma (ducking)
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    @Volatile private var duckK = 1f
    private var duckUntil = 0L
    private val duckStep = object : Runnable {
        override fun run() {
            val now = android.os.SystemClock.uptimeMillis()
            if (now >= duckUntil) {
                duckK = (duckK + 0.06f).coerceAtMost(1f)
                updateVolume()
                if (duckK < 1f) main.postDelayed(this, 50)
            } else main.postDelayed(this, 50)
        }
    }

    /** Müziği [k] oranına çeker, [secs] saniye tutar, sonra ~0,8 sn'de geri açar */
    fun duck(k: Float, secs: Float) {
        main.post {
            duckK = minOf(duckK, k)
            duckUntil = android.os.SystemClock.uptimeMillis() + (secs * 1000).toLong()
            updateVolume()
            main.removeCallbacks(duckStep)
            main.postDelayed(duckStep, 50)
        }
    }

    /** Uygulama ön planda mı: arka plandayken ekran değişse de (oturum düşüp lobiye dönmek gibi) müzik başlamaz */
    @Volatile private var foreground = true

    fun music(name: String) {
        if (current == name && player != null) { updateVolume(); return }
        current = name
        quiet { player?.release() }
        player = null
        val c = ctx ?: return
        quiet {
            val fd = c.assets.openFd("Music/${AssetName.of(name)}.ogg")
            player = MediaPlayer().apply {
                setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
                fd.close()
                isLooping = true
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                prepare()
                if (foreground) start()
            }
            updateVolume()
        }
    }

    fun updateVolume() {
        val s = Settings.current
        val v = if (filming) 0f else (s.master * s.music).coerceIn(0f, 1f) * 0.6f * duckK
        quiet { player?.setVolume(v, v) }
    }

    fun pauseMusic() { foreground = false; quiet { player?.pause() }; desk.post { for (t in tracks) quiet { t.player.pause() } } }
    fun resumeMusic() { foreground = true; quiet { player?.start(); updateVolume() }; desk.post { for (t in tracks) quiet { if (!t.done) t.player.start() } } }

    // ------------------------------------------------------------------ açılışın sesleri
    private enum class Part { Bed, Score, Voice }
    /** Bir ses kuşağı: [level] istenen güce [pace] hızıyla gider; susan kuşak kapanır */
    private class Track(val player: MediaPlayer, val part: Part) { var level = 0f; var goal = 1f; var pace = 1f; @Volatile var done = false }
    private val tracks = ArrayList<Track>()
    private val desk by lazy { android.os.Handler(android.os.HandlerThread("zenvex-film").apply { start() }.looper) }
    /** Açılış kendi müziğini çalarken oyunun müziği susar */
    @Volatile private var filming = false
    private var mixing = false
    private val mixer = object : Runnable {
        override fun run() {
            val s = Settings.current; val talk = tracks.any { it.part == Part.Voice && !it.done }
            val it = tracks.iterator()
            while (it.hasNext()) {
                val t = it.next()
                t.level += (t.goal - t.level).coerceIn(-t.pace * 0.05f, t.pace * 0.05f)
                if (t.done || t.goal <= 0f && t.level <= 0.001f) { quiet { t.player.release() }; it.remove(); continue }
                // konuşma sırasında ortam ve müzik biraz geri çekilir
                val v = s.master * t.level * when (t.part) { Part.Bed -> s.ambient / 0.6f * 0.8f * (if (talk) 0.62f else 1f); Part.Score -> s.music / 0.6f * 0.8f * (if (talk) 0.58f else 1f); Part.Voice -> s.speech }
                quiet { t.player.setVolume(v.coerceIn(0f, 1f), v.coerceIn(0f, 1f)) }
            }
            mixing = tracks.isNotEmpty()
            if (mixing) desk.postDelayed(this, 50)
            else if (filming) { filming = false; duck(0.05f, 0.1f) }
        }
    }

    private fun open(part: Part, file: String, from: Long, size: Long, goal: Float, fade: Float) {
        val c = ctx ?: return
        quiet {
            val t = Track(MediaPlayer(), part)
            t.player.apply {
                c.assets.openFd(file).use { setDataSource(it.fileDescriptor, it.startOffset + from, if (size > 0) size else it.length) }
                isLooping = part == Part.Bed
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(if (part == Part.Voice) AudioAttributes.CONTENT_TYPE_SPEECH else AudioAttributes.CONTENT_TYPE_MUSIC).build())
                setOnCompletionListener { t.done = true }
                prepare()
                t.goal = goal; t.level = if (fade <= 0.05f) goal else 0f; t.pace = goal / fade.coerceAtLeast(0.05f)
                setVolume(0f, 0f)
                if (foreground) start()
            }
            tracks += t
        }
        if (!filming && part != Part.Voice) { filming = true; updateVolume() }
        desk.removeCallbacks(mixer); mixer.run()
    }
    private fun hush(part: Part, fade: Float) { for (t in tracks) if (t.part == part) { t.goal = 0f; t.pace = t.level.coerceAtLeast(0.01f) / fade.coerceAtLeast(0.05f) } }

    /** Sürekli arka ses: öncekinin yerini [seconds] sürede alır; "-" susturur */
    fun bed(name: String, volume: Float, seconds: Float) { desk.post { hush(Part.Bed, seconds); if (name != "-") open(Part.Bed, "Film/$name.ogg", 0, 0, volume, seconds) } }
    /** Bir kez çalan müzik */
    fun score(name: String, volume: Float) { desk.post { hush(Part.Score, 1.2f); if (name != "-") open(Part.Score, "Film/$name.ogg", 0, 0, volume, 0f) } }
    /** Paketin içindeki konuşma kaydı; yeni konuşma öncekini keser */
    fun voice(file: String, from: Long, size: Long) { desk.post { hush(Part.Voice, 0.06f); open(Part.Voice, file, from, size, 1f, 0f) } }
    fun filmStop(seconds: Float) { desk.post { for (p in Part.values()) hush(p, if (p == Part.Voice) 0.1f else seconds) } }
}

/**
 * Çok dil. Kaynak dil Türkçe ve anahtar metnin kendisidir (Tools/Languages.py toplar); her dilin
 * Assets/Languages/<Dil>.json dosyası "Türkçe metin" → "çeviri" eşlemesidir.
 *
 * Ekrana gelen metin önce birebir aranır; bulunamazsa değişkenli şablonlarla ("Seviye {0} Gerekli") eşleştirilir ve
 * yakalanan parçalar (ör. eşya adı) da ayrıca çevrilir. Böylece arayüz, Rust çekirdeği ve sunucudan gelen metinler
 * çağrı yerlerinde değişiklik gerekmeden çevrilir. Sonuçlar küçük bir önbellekte tutulur (oyun ekranı her kare çizer).
 */
object I18n {
    /** desteklenen diller: kod → kendi dilindeki adı */
    val LANGS = linkedMapOf(
        "tr" to "Türkçe", "en" to "English", "es" to "Español", "pt" to "Português (Brasil)", "ru" to "Русский",
        "de" to "Deutsch", "fr" to "Français", "it" to "Italiano", "id" to "Bahasa Indonesia", "ar" to "العربية",
    )

    /** dil kodu → Assets/Languages içindeki dosya */
    val FILES = mapOf(
        "en" to "English", "es" to "Spanish", "pt" to "Portuguese", "ru" to "Russian", "de" to "German",
        "fr" to "French", "it" to "Italian", "id" to "Indonesian", "ar" to "Arabic",
    )

    /** Compose durumu: dil değişince ekrandaki tüm yazılar yeniden çizilir */
    var lang by androidx.compose.runtime.mutableStateOf("tr")
        private set
    /** Türkçe dışındaki dillerde "Her Kelime Büyük" dönüşümü yapılmaz (çeviriler doğru yazımla gelir) */
    val turkish get() = lang == "tr"
    /** sağdan sola yazılan dil */
    val rtl get() = lang == "ar"

    private class Tpl(val re: Regex, val out: String, val anchor: String, val weight: Int)

    @Volatile private var exact: Map<String, String> = emptyMap()
    @Volatile private var templates: List<Tpl> = emptyList()
    private val cache = object : LinkedHashMap<String, String>(512, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?) = size > 4000
    }

    /** cihaz dili destekleniyorsa o, değilse İngilizce (Türkçe cihazda Türkçe) */
    fun deviceDefault(): String {
        val l = Locale.getDefault().language.lowercase(Locale.ROOT)
        return if (l in LANGS) l else "en"
    }

    fun load(ctx: Context, code: String) {
        val c = if (code in LANGS) code else "en"
        val map = if (c == "tr") emptyMap() else runCatching {
            ctx.assets.open("Languages/${FILES[c]}.json").bufferedReader(Charsets.UTF_8).use { parse(it.readText()) }
        }.getOrDefault(emptyMap())
        install(c, map)
    }

    /** testler ve yükleyici için: eşlemeyi doğrudan kurar */
    fun install(code: String, map: Map<String, String>) {
        val ex = HashMap<String, String>(map.size * 2)
        val tp = ArrayList<Tpl>()
        for ((k, v) in map) {
            if (v.isEmpty()) continue
            if (PH.containsMatchIn(k)) template(k, v)?.let { tp += it } else ex[k] = v
        }
        tp.sortByDescending { it.weight }
        synchronized(cache) { cache.clear() }
        exact = ex; templates = tp; lower = null; lang = code
    }

    fun parse(json: String): Map<String, String> {
        val o = JSONObject(json)
        val m = HashMap<String, String>(o.length() * 2)
        for (k in o.keys()) m[k] = o.optString(k)
        return m
    }

    private val PH = Regex("\\{(\\d+)\\}")

    private fun template(k: String, v: String): Tpl? {
        val parts = PH.split(k)
        val literal = parts.joinToString("")
        if (literal.count { it.isLetter() } < 2) return null
        val sb = StringBuilder("^")
        val m = PH.findAll(k).toList()
        for ((i, p) in parts.withIndex()) {
            sb.append(Regex.escape(p))
            if (i < m.size) sb.append("(.+?)")
        }
        sb.append("$")
        // çeviride {n} → n. yakalanan grup; sırası dile göre değişebilir
        val idx = m.map { it.groupValues[1].toInt() }
        var out = v
        // önce geçici işaretlere, sonra grup numaralarına çevir (yer değiştirmede karışmasın)
        for ((g, n) in idx.withIndex()) out = out.replace("{$n}", "\u0000$g\u0000")
        return Tpl(Regex(sb.toString(), RegexOption.DOT_MATCHES_ALL), out, parts.maxBy { it.length }.trim(), literal.length)
    }

    /** arayüz yazısı: çeviri; Türkçede (ya da çevirisi yoksa) tek satır yazılar Her Kelime Büyük */
    fun show(s: String, single: Boolean): String {
        val r = t(s)
        return if (single && (lang == "tr" || r == s)) r.titleTr() else r
    }

    /** metni etkin dile çevirir; Türkçede ve bilinmeyen metinde aynen döner */
    fun t(raw: String): String {
        val s = OfflineText.swap(raw)
        if (lang == "tr" || s.isEmpty()) return s
        if (s.none { it.isLetter() }) return if (s.indexOf('%') >= 0) percent(s) else s
        synchronized(cache) { cache[s] }?.let { return it }
        val r = percent(resolve(s, 0))
        synchronized(cache) { cache[s] = r }
        return r
    }

    // ---- sayılar: ayraç dile göre (20.000 İngilizcede "yirmi" okunur), rakamlar her cihazda aynı (0-9)
    /** Tam sayı, binlik ayracıyla: tr 20.000 · en 20,000 · fr 20 000 */
    fun num(n: Long): String {
        val sep = when (lang) { "en", "ar" -> ','; "fr", "ru" -> '\u00A0'; else -> '.' }
        return String.format(Locale.US, "%,d", n).replace(',', sep) // ROOT Android'de binlik ayracı koymuyor
    }

    /** Para: 100.000'e kadar tam, sonra kısaltılmış (tr 123,4 B · 12,50 M · 1,25 Mr; ötekiler K, M, B) */
    fun money(n: Long): String {
        val (v, u) = when {
            n < 100_000 -> return num(n)
            n < 1_000_000 -> String.format(Locale.ROOT, "%.1f", n / 1_000.0) to if (turkish) "B" else "K"
            n < 1_000_000_000 -> String.format(Locale.ROOT, "%.2f", n / 1_000_000.0) to "M"
            else -> String.format(Locale.ROOT, "%.2f", n / 1_000_000_000.0) to if (turkish) "Mr" else "B"
        }
        return (if (lang == "en" || lang == "ar") v else v.replace('.', ',')) + " " + u
    }

    /** Türkçe yüzde yazımı (%10) öteki dillerde sayının arkasına geçer (10%) */
    fun percent(s: String): String = PCT.replace(s) { it.groupValues[1] + "%" }
    private val PCT = Regex("(?<![\\d%])%(\\d+(?:[.,]\\d+)?)")

    private fun resolve(s: String, depth: Int): String {
        // baştaki/sondaki boşluk ve satır sonları korunur
        val a = s.indexOfFirst { !it.isWhitespace() }
        if (a < 0) return s
        val b = s.indexOfLast { !it.isWhitespace() }
        val core = s.substring(a, b + 1)
        val r = lookup(core, depth) ?: (if (core.contains('\n')) core.split('\n').joinToString("\n") { resolve(it, depth) } else null)
            ?: lookupLoose(core, depth) ?: core
        return s.substring(0, a) + r + s.substring(b + 1)
    }

    private fun lookup(core: String, depth: Int): String? {
        exact[core]?.let { return it }
        // "Seviye Şampiyonu #1": sıra ekli ad, "Seviye {0}" gibi kısa şablonlardan önce denenir
        val h = core.lastIndexOf(" #")
        if (h > 0 && core.length > h + 2 && (h + 2 until core.length).all { core[it].isDigit() })
            exact[core.substring(0, h)]?.let { return it + core.substring(h) }
        if (depth > 2) return null
        for (t in templates) {
            if (t.anchor.isNotEmpty() && !core.contains(t.anchor)) continue
            val m = t.re.matchEntire(core) ?: continue
            var out = t.out
            for (g in 1 until m.groupValues.size) {
                val part = m.groupValues[g]
                out = out.replace("\u0000${g - 1}\u0000", if (part.any { it.isLetter() }) resolve(part, depth + 1) else part)
            }
            return out
        }
        return null
    }

    /** "A · B" ve "A: B" gibi birleşik metinler parça parça çevrilir */
    private fun lookupLoose(core: String, depth: Int): String? {
        if (depth > 2) return null
        // "2× Bandaj", "+1 Kemik": adet öndedir, eşya adı çevrilir
        COUNT.matchEntire(core)?.let { m -> val r = resolve(m.groupValues[2], depth + 1); return if (r != m.groupValues[2]) m.groupValues[1] + r else null }
        // "Metin (+20 altın, 2× Bandaj)": metin ve ayraç içi ayrı ayrı (metnin kendi virgülleri bölünmesin)
        val o = core.lastIndexOf(" (")
        if (o > 0 && core.endsWith(")")) {
            val bas = resolve(core.substring(0, o), depth + 1)
            val ic = core.substring(o + 2, core.length - 1).split(", ").joinToString(", ") { resolve(it, depth + 1) }
            val r = "$bas ($ic)"
            if (r != core) return r
        }
        for (sep in SEPS) {
            if (!core.contains(sep)) continue
            val parts = core.split(sep)
            var any = false
            val out = parts.joinToString(sep) { p ->
                val r = resolve(p, depth + 1)
                if (r != p) any = true
                r
            }
            if (any) return out
        }
        // tek kelimenin büyük/küçük harf farkı (PT tek satırı Her Kelime Büyük yazar)
        exactCase(core)?.let { return it }
        return null
    }

    private val COUNT = Regex("([+−-]?\\d+(?:× ?| ))(.+)")
    private val SEPS = listOf(" · ", " — ", " | ", ": ", " - ", ", ")

    @Volatile private var lower: Map<String, String>? = null
    private fun exactCase(core: String): String? {
        val l = lower ?: exact.entries.associate { it.key.lowercase(TR) to it.value }.also { lower = it }
        return l[core.lowercase(TR)]
    }

    private val TR = Locale.forLanguageTag("tr-TR")
}

/** kısaltma: "metin".tr() */
fun String.tr(): String = I18n.t(this)

/**
 * Cihaz bildirimleri: posta/hediye, özel mesaj, etkinlik duyurusu, arkadaşlık isteği, klan daveti.
 * Arka plandaki işçi 15 dakikada bir sunucuya sorar (zx_notify); oyun açıkken bildirim gösterilmez (oyunda rozetler var).
 * Her tür Ayarlar > Bildirimler'den ayrı kapatılır. Etkinlik duyurusu ticari elektronik iletidir (6563): yalnız oyuncu
 * açıkça onay verdiyse gönderilir (varsayılan kapalı) ve her bildirimde tek dokunuşla ret düğmesi bulunur.
 */
object Notifier {
    const val CH_MAIL = "posta"
    const val CH_DM = "mesaj"
    const val CH_EVENT = "etkinlik"
    @Volatile var foreground = false

    /** Bildirim türleri (Ayarlar > Bildirimler): posta/hediye, özel mesaj, arkadaşlık ve klan */
    const val K_MAIL = "n_mail"
    const val K_DM = "n_dm"
    const val K_SOCIAL = "n_social"
    fun enabled(ctx: Context, k: String) = ctx.getSharedPreferences(Legal.PREFS, Context.MODE_PRIVATE).getBoolean(k, true)
    fun setEnabled(ctx: Context, k: String, on: Boolean) = ctx.getSharedPreferences(Legal.PREFS, Context.MODE_PRIVATE).edit().putBoolean(k, on).apply()

    fun channels(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(NotificationChannel(CH_MAIL, I18n.t("Posta Ve Hediyeler"), NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel(CH_DM, I18n.t("Özel Mesajlar"), NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(CH_EVENT, I18n.t("Etkinlik Duyuruları"), NotificationManager.IMPORTANCE_DEFAULT))
    }

    /** Giriş yapılıysa düzenli kontrolü kurar (aynı iş tekrar kurulmaz). */
    fun schedule(ctx: Context) {
        channels(ctx)
        val req = PeriodicWorkRequestBuilder<Worker>(15, TimeUnit.MINUTES)
        if (Mode.online) req.setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
        WorkManager.getInstance(ctx).run {
            // iki biçimin işi ayrı adla durur: çevrimdışı olan internet beklemez
            cancelUniqueWork(if (Mode.online) "zx_notify_yerel" else "zx_notify")
            enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, req.build())
        }
    }

    fun cancel(ctx: Context) = WorkManager.getInstance(ctx).cancelUniqueWork(WORK)
    private val WORK get() = if (Mode.online) "zx_notify" else "zx_notify_yerel"

    /** Bir kez sor ve göster (işçi ve test için). */
    fun poll(ctx: Context) {
        val prefs = ctx.getSharedPreferences(Account.PREFS, Context.MODE_PRIVATE)
        val key = prefs.getString("key", "") ?: ""
        val id = prefs.getLong("id", -1L)
        if (key.isEmpty() || id < 0) return
        // işçi uygulama kapalıyken çalışır: dil ve çevrimdışı kayıt henüz açılmamıştır
        if (GameSession.handle == 0L) { Settings.load(ctx); if (!Mode.online) GameSession.openLocalState(ctx) }
        val np = ctx.getSharedPreferences("notify", Context.MODE_PRIVATE)
        // ilk çalışmada geçmiş birikmiş postalar için bildirim yağmuru olmasın
        val since = np.getLong("since", System.currentTimeMillis())
        val o = JSONObject(Backend.rpcSync("zx_notify", JSONObject().put("p_id", id).put("p_key", key).put("p_since", since)))
        np.edit().putLong("since", o.optLong("now", System.currentTimeMillis())).apply()
        if (foreground) return
        show(ctx, o)
    }

    fun show(ctx: Context, o: JSONObject) {
        val mails = if (enabled(ctx, K_MAIL)) o.optJSONArray("mails") else null
        for (i in 0 until (mails?.length() ?: 0)) {
            val m = mails!!.getJSONObject(i)
            val gift = m.optInt("gems") > 0 || m.optInt("gold") > 0 || m.optInt("items") > 0
            val title = when (m.optString("kind")) { "event" -> if (gift) "Etkinlik Ödülü!" else "Duyuru"; "system" -> "Sistem Mesajı"; else -> if (gift) "Hediye Geldi!" else "Yeni Posta" }
            val parts = buildList {
                if (m.optInt("gems") > 0) add("${m.optInt("gems")} Elmas")
                if (m.optInt("gold") > 0) add("${m.optInt("gold")} Altın")
                if (m.optInt("items") > 0) add("${m.optInt("items")} Eşya")
            }
            post(ctx, CH_MAIL, 1000 + (m.optLong("id") % 100000).toInt(), title,
                m.optString("title") + (if (parts.isNotEmpty()) " · " + parts.joinToString(", ") else "") + " — " + m.optString("sender"))
        }
        val dms = if (enabled(ctx, K_DM)) o.optJSONArray("dms") else null
        for (i in 0 until (dms?.length() ?: 0)) {
            val d = dms!!.getJSONObject(i)
            val n = d.optInt("n")
            post(ctx, CH_DM, 3000 + d.optString("from").hashCode() % 1000, d.optString("from") + if (n > 1) " ($n Mesaj)" else "", d.optString("text"))
        }
        // ticari ileti: yalnız onay varsa; gönderen belli, ret yolu bildirimin içinde
        if (Legal.promoAllowed(ctx)) o.optJSONObject("event")?.let { e ->
            post(ctx, CH_EVENT, 5000, "Yeni Etkinlik: " + e.optString("title"),
                "Zenvex Online'da yeni bir etkinlik başladı; ayrıntılar oyunda. Bu duyuruları almak istemiyorsan \"Bu Duyuruları Kapat\"a dokun.", promo = true)
        }
        if (enabled(ctx, K_SOCIAL) && o.optInt("friends") > 0) post(ctx, CH_DM, 6000, "Arkadaşlık İsteği", "${o.optInt("friends")} yeni arkadaşlık isteğin var.")
        if (enabled(ctx, K_SOCIAL) && o.optInt("invites") > 0) post(ctx, CH_MAIL, 6001, "Klan Daveti", "Bir klan seni aralarına çağırıyor.")
    }

    private fun post(ctx: Context, ch: String, id: Int, title: String, text: String, promo: Boolean = false) {
        if (!NotificationManagerCompat.from(ctx).areNotificationsEnabled()) return
        val pi = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val b = NotificationCompat.Builder(ctx, ch)
            .setSmallIcon(R.drawable.ic_notify)
            .setColor(0xFFFFB347.toInt())
            .setContentTitle(I18n.t(title))
            .setContentText(I18n.t(text))
            .setStyle(NotificationCompat.BigTextStyle().bigText(I18n.t(text)))
            .setAutoCancel(true)
            .setContentIntent(pi)
        if (promo) {
            val off = PendingIntent.getBroadcast(ctx, 1, Intent(ctx, PromoOptOut::class.java).putExtra("id", id), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            b.addAction(0, I18n.t("Bu Duyuruları Kapat"), off)
        }
        quiet { NotificationManagerCompat.from(ctx).notify(id, b.build()) }
    }

    /** Bildirimdeki "Bu Duyuruları Kapat": ticari ileti onayı geri alınır ve sunucuya kaydedilir (6563 m.8: kolay ret). */
    class PromoOptOut : android.content.BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            ctx.getSharedPreferences(Legal.PREFS, Context.MODE_PRIVATE).edit().putBoolean(Legal.KEY_PROMO, false).apply()
            Legal.promo.value = false
            quiet { NotificationManagerCompat.from(ctx).cancel(intent.getIntExtra("id", 5000)) }
            val ap = ctx.getSharedPreferences("account", Context.MODE_PRIVATE)
            val key = ap.getString("key", "").orEmpty(); val acc = ap.getLong("id", -1L)
            if (key.isEmpty() || acc < 0) return
            val pending = goAsync()
            Thread {
                quiet {
                    Backend.rpcSync("zx_consent", JSONObject().put("p_id", acc).put("p_key", key).put("p_kind", "promo").put("p_version", 0).put("p_granted", false))
                }
                pending.finish()
            }.start()
        }
    }

    class Worker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
        override suspend fun doWork(): Result = runCatching { poll(applicationContext) }.fold({ Result.success() }, { Result.retry() })
    }
}

/**
 * Isınma koruması: cihaz ısındıkça (Android termal durumu) kare sınırını ve parçacık yoğunluğunu kademeli düşürür. Soğuyunca
 * eski değerlere döner. Sistem kendi kısmadan önce davranıldığı için takılma yerine akıcı ama biraz daha az kare görülür.
 */
/**
 * Beklenmedik kapanma: nedeni telefonda saklanır, oyuncu Ayarlar > Performans'tan kopyalayıp gönderebilir; hiçbir yere kendiliğinden gitmez.
 * Dünyaya girer girmez iki kez üst üste kapanan oyun, üçüncü girişte düşük grafikle açılır.
 */
object Closing {
    /** son kapanmanın metni; boşsa yoktur */
    var text by androidx.compose.runtime.mutableStateOf("")
        private set
    /** bu açılıştan önceki oturum kendi kendine kapandı */
    var fresh = false
        private set
    private lateinit var file: File
    private lateinit var prefs: android.content.SharedPreferences
    private val hand = android.os.Handler(android.os.Looper.getMainLooper())
    private val steady = Runnable { settled() }

    fun init(ctx: Context) {
        val app = ctx.applicationContext
        file = File(app.filesDir, "Last_Closing.txt"); prefs = app.getSharedPreferences("closing", Context.MODE_PRIVATE)
        val old = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            quiet { file.writeText(head() + "\n" + t.name + "\n" + android.util.Log.getStackTraceString(e).take(12_000)); prefs.edit().putBoolean("thrown", true).commit() }
            old?.uncaughtException(t, e)
        }
        fresh = prefs.getBoolean("thrown", false)
        if (fresh) prefs.edit().remove("thrown").apply()
        if (Build.VERSION.SDK_INT >= 30) quiet { system(app) }
        text = if (file.exists()) runCatching { file.readText() }.getOrDefault("") else ""
    }

    private fun head() = "Zenvex Online ${com.zenvex.online.BuildConfig.VERSION_NAME} (${com.zenvex.online.BuildConfig.VERSION_CODE}) · Android ${Build.VERSION.RELEASE} (${Build.VERSION.SDK_INT}) · ${Build.MANUFACTURER} ${Build.MODEL} · ${Build.SUPPORTED_ABIS.firstOrNull()}"

    @androidx.annotation.RequiresApi(30)
    private fun nameOf(e: android.app.ApplicationExitInfo): String? = when (e.reason) {
        android.app.ApplicationExitInfo.REASON_CRASH -> "crash"
        android.app.ApplicationExitInfo.REASON_CRASH_NATIVE -> "native crash"
        android.app.ApplicationExitInfo.REASON_ANR -> "not responding"
        android.app.ApplicationExitInfo.REASON_LOW_MEMORY -> "low memory"
        android.app.ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "resource limit"
        android.app.ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "could not start"
        android.app.ApplicationExitInfo.REASON_SIGNALED, android.app.ApplicationExitInfo.REASON_OTHER ->
            if (e.importance <= android.app.ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE) "stopped by the system" else null
        else -> null
    }

    /** Sistemin kendi kaydı: yerel kod çökmesi, bellek sınırı ve yanıt vermeme burada görünür */
    @androidx.annotation.RequiresApi(30)
    private fun system(app: Context) {
        val am = app.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
        // güncellemeden önceki sürümün kapanması da burada durur: en yeni çökme aranır
        val all = am.getHistoricalProcessExitReasons(app.packageName, 0, 16); val seen = prefs.getLong("seen", 0L)
        val last = all.firstOrNull { it.timestamp > seen && nameOf(it) != null } ?: return
        // on beş dakika içinde iki çökme: ilk giriş de düşük grafikle denenir
        val before = all.firstOrNull { it.timestamp > seen && it.timestamp < last.timestamp && nameOf(it) != null }
        prefs.edit().putLong("seen", last.timestamp).apply { if (before != null && last.timestamp - before.timestamp < 900_000L) putInt("entering", 2) }.apply()
        val name = nameOf(last)
        val trace = if (last.reason == android.app.ApplicationExitInfo.REASON_CRASH) "" else
            runCatching { last.traceInputStream?.use { readable(it.readBytes()) } }.getOrNull().orEmpty()
        val stack = if (fresh && file.exists()) file.readText().substringAfter("\n") else ""
        file.writeText("${head()}\n${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT).format(last.timestamp)} · $name (${last.reason}/${last.status}) · ${last.pss / 1024} MB, ${last.rss / 1024} MB\n${last.description.orEmpty()}\n$stack$trace".take(16_000))
        fresh = true
    }

    /** Yerel çökmenin kaydı ikilidir: içindeki okunur satırlar (işlev adları, neden) yeter */
    private fun readable(b: ByteArray): String {
        val out = StringBuilder(); val line = StringBuilder()
        for (x in b) {
            val ch = x.toInt().toChar()
            if (ch in ' '..'~') line.append(ch) else { if (line.length >= 6) out.append(line).append('\n'); line.setLength(0) }
            if (out.length > 12_000) break
        }
        return out.toString()
    }

    /** Dünyaya giriliyor. Son iki giriş hemen kapandıysa true: çağıran düşük grafikle açar */
    fun entering(): Boolean {
        val n = prefs.getInt("entering", 0)
        prefs.edit().putInt("entering", if (n >= 2) 1 else n + 1).commit()
        hand.removeCallbacks(steady); hand.postDelayed(steady, 40_000)
        return n >= 2
    }
    /** Kapanma haberi bir kez verilir */
    fun seen(): Boolean { val f = fresh; fresh = false; return f }
    /** Oyun yerinde duruyor ya da oyuncu kendisi çıktı */
    fun settled() { hand.removeCallbacks(steady); if (::prefs.isInitialized) prefs.edit().putInt("entering", 0).apply() }
}

object Thermal {
    @Volatile private var status = 0
    /** öngörülen durum (Android 11+ ısınma payı tahmini): sistem kısmadan, cihaz ısınmadan önce hafifçe yavaşla */
    @Volatile private var predicted = 0
    private var pm: PowerManager? = null
    private var lastPoll = 0L

    /** pil sıcaklığından gelen basamak: ısı durumunu bildirmeyen eski telefonlarda tek ölçü budur */
    @Volatile private var warm = 0

    private val level: Int get() = maxOf(status, predicted, warm)

    /** Pil sıcaklığı (derece): 40 hafif, 43 orta, 46 güçlü yavaşlama; bir derece soğumadan geri dönmez */
    fun battery(degrees: Float) {
        val up = when { degrees >= 46f -> 4; degrees >= 43f -> 3; degrees >= 40f -> 2; else -> 0 }
        val down = when { degrees >= 45f -> 4; degrees >= 42f -> 3; degrees >= 39f -> 2; else -> 0 }
        warm = if (up > warm) up else minOf(warm, maxOf(up, down))
    }

    /** termal duruma göre kare sınırı (0 = sınır yok) */
    val fpsCap: Int get() = when { level >= 4 -> 30; level >= 3 -> 36; level >= 2 -> 48; level >= 1 -> 55; else -> 0 }

    /** parçacık/efekt çarpanı */
    val fxK: Float get() = when { level >= 4 -> 0.5f; level >= 3 -> 0.65f; level >= 2 -> 0.85f; level >= 1 -> 0.95f; else -> 1f }

    fun init(ctx: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        quiet {
            val p = ctx.applicationContext.getSystemService(Context.POWER_SERVICE) as PowerManager
            pm = p
            status = p.currentThermalStatus
            p.addThermalStatusListener { s -> status = s }
        }
    }

    /**
     * Oyun döngüsünden çağrılır; 10 sn'de bir sistemin 10 sn sonrası için ısınma payı tahminini okur (1.0 = kısma sınırı).
     * Pay %75'i geçince hafif, %88'i geçince orta, %96'yı geçince güçlü yavaşlama; düşünce kademeli geri döner.
     */
    fun poll(nowMs: Long) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || nowMs - lastPoll < 10_000L) return
        lastPoll = nowMs
        val h = runCatching { pm?.getThermalHeadroom(10) ?: Float.NaN }.getOrDefault(Float.NaN)
        if (h.isNaN()) return
        val want = when { h >= 0.96f -> 3; h >= 0.88f -> 2; h >= 0.75f -> 1; else -> 0 }
        // yükselişte hemen, düşüşte bir basamak (kare hızı inip çıkıp titremesin)
        predicted = if (want >= predicted) want else predicted - 1
    }
}

/**
 * Uzun oyunun ölçümü (Ayarlar > Performans): oyun süresi, pil sıcaklığının gidişi, kare süresi, bellek. Telefonun ısınıp ısınmadığı
 * buradan görülür; hiçbir yere gönderilmez.
 */
object Performance {
    /** oyunda geçen süre (sn) */
    @Volatile var played = 0f; private set
    /** pil sıcaklığı: ilk ölçüm, şimdiki, en yüksek (derece; 0 ölçülmedi) */
    @Volatile var firstHeat = 0f; private set
    @Volatile var heat = 0f; private set
    @Volatile var topHeat = 0f; private set
    /** dakikada bir pil sıcaklığı (son 6 saat) */
    val heatLine = ArrayList<Float>()
    /** karenin işlemci süresi (ms, yumuşatılmış) ve çizim çağrısı */
    @Volatile var frame = 0f; private set
    @Volatile var draws = 0
    private var lastRead = 0L
    private var lastMinute = -1

    fun frame(dt: Float, work: Float) {
        played += dt
        frame = if (frame == 0f) work else frame + (work - frame) * 0.02f
    }

    /** Oyun döngüsünden: 30 sn'de bir pil sıcaklığını okur */
    fun poll(ctx: Context, nowMs: Long) {
        if (nowMs - lastRead < 30_000L && lastRead != 0L) return
        lastRead = nowMs
        val b = quiet2 { ctx.registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED)) } ?: return
        val t = b.getIntExtra(android.os.BatteryManager.EXTRA_TEMPERATURE, 0) / 10f
        if (t <= 0f) return
        if (firstHeat == 0f) firstHeat = t
        heat = t; topHeat = maxOf(topHeat, t)
        Thermal.battery(t)
        val minute = (played / 60f).toInt()
        if (minute != lastMinute) { lastMinute = minute; synchronized(heatLine) { heatLine += t; if (heatLine.size > 360) heatLine.removeAt(0) } }
    }

    fun memory(): Int { val m = Debug.MemoryInfo(); Debug.getMemoryInfo(m); return m.totalPss / 1024 }

    private inline fun <T> quiet2(f: () -> T?): T? = runCatching(f).getOrNull()
}

/**
 * Katmanlı istemci güvenliği. Sunucu oturum açarken bu bilgileri alır:
 *  - sig: uygulama imzası bizim mi (Integrity)        → değilse giriş yok
 *  - dbg: hata ayıklayıcı bağlı mı                     → bağlıysa giriş yok
 *  - hook: Frida / Xposed / LSPosed izi var mı          → varsa giriş yok
 *  - root, emu: root / emülatör                         → yalnız kayda geçer (yönetici görür)
 *  - id: cihaz kimliği (ANDROID_ID + uygulama tuzu, SHA-256) → cihaz yasağı ve çoklu hesap tespiti
 */
object Guard {
    @SuppressLint("HardwareIds")
    fun deviceId(ctx: Context): String {
        val aid = SystemSettings.Secure.getString(ctx.contentResolver, SystemSettings.Secure.ANDROID_ID).orEmpty()
        val raw = "zx|$aid|${Build.MANUFACTURER}|${Build.MODEL}|${Build.BOARD}"
        return MessageDigest.getInstance("SHA-256").digest(raw.toByteArray()).joinToString("") { "%02x".format(it) }.take(40)
    }

    private fun anyExists(paths: List<String>) = paths.any { runCatching { File(it).exists() }.getOrDefault(false) }

    fun rooted(): Boolean =
        Build.TAGS?.contains("test-keys") == true ||
            anyExists(listOf("/system/bin/su", "/system/xbin/su", "/sbin/su", "/system/app/Superuser.apk", "/data/adb/magisk",
                "/data/adb/modules", "/system/bin/magisk", "/data/local/xbin/su", "/data/local/bin/su"))

    fun emulator(): Boolean {
        val f = Build.FINGERPRINT.orEmpty().lowercase()
        val h = Build.HARDWARE.orEmpty().lowercase()
        return f.startsWith("generic") || f.contains("emulator") || h.contains("goldfish") || h.contains("ranchu") ||
            Build.MODEL.orEmpty().contains("sdk_gphone", true) || Build.PRODUCT.orEmpty().contains("sdk", true)
    }

    fun hooked(): Boolean {
        // Xposed / LSPosed sınıfları
        val xposed = listOf("de.robv.android.xposed.XposedBridge", "org.lsposed.lspd.core.Main").any {
            runCatching { Class.forName(it); true }.getOrDefault(false)
        }
        if (xposed) return true
        // Frida: belleğe yüklenmiş ajan ya da açık varsayılan port
        val maps = runCatching { File("/proc/self/maps").readText() }.getOrDefault("")
        if (maps.contains("frida", true) || maps.contains("gadget", true) || maps.contains("libxposed", true)) return true
        return runCatching { Socket().use { s -> s.connect(InetSocketAddress("127.0.0.1", 27042), 60); true } }.getOrDefault(false)
    }

    fun debugging(): Boolean = Debug.isDebuggerConnected() || Debug.waitingForDebugger()

    /** Oturum açılışında sunucuya giden cihaz raporu (ağ iş parçacığında çağrılmalı: port denemesi var). */
    fun report(ctx: Context): JSONObject = JSONObject()
        .put("id", deviceId(ctx))
        .put("model", "${Build.MANUFACTURER} ${Build.MODEL}".take(60))
        .put("sdk", Build.VERSION.SDK_INT)
        .put("app", com.zenvex.online.BuildConfig.VERSION_NAME)
        .put("sig", Integrity.ok)
        .put("dbg", debugging())
        .put("hook", hooked())
        .put("root", rooted())
        .put("emu", emulator())
        .put("installer", runCatching {
            if (Build.VERSION.SDK_INT >= 30) ctx.packageManager.getInstallSourceInfo(ctx.packageName).installingPackageName
            else @Suppress("DEPRECATION") ctx.packageManager.getInstallerPackageName(ctx.packageName)
        }.getOrNull() ?: "")
}

/**
 * Kurcalama koruması: APK'nın imza sertifikası beklenen parmak iziyle eşleşmezse (yeniden paketlenmiş / değiştirilmiş APK)
 * ya da sürüm derlemesine hata ayıklayıcı bağlanmışsa çevrimiçi özellikler kapanır. Sunucu ayrıca her isteği hesap anahtarıyla doğrular.
 */
object Integrity {
    /**
     * Kabul edilen imza sertifikaları (SHA-256): derlemeyi imzalayan anahtardan hesaplanır (app/build.gradle.kts), Play imzası
     * varsa o da eklenir. Böylece mağaza anahtarıyla imzalanan sürüm de çevrimiçi oynar.
     */
    private val expected: Set<String> = com.zenvex.online.BuildConfig.CERT_SHA256.split(',').filter { it.isNotBlank() }.toSet()

    @Volatile var ok = true
        private set
    @Volatile var reason = ""
        private set

    fun check(ctx: Context) {
        val sig = runCatching { signingSha256(ctx) }.getOrDefault(emptyList())
        val debuggable = (ctx.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        ok = when {
            sig.none { it in expected } -> { reason = "Uygulama imzası doğrulanamadı. Oyunu resmi kaynaktan yükle."; false }
            !debuggable && Debug.isDebuggerConnected() -> { reason = "Hata ayıklayıcı algılandı."; false }
            else -> true
        }
    }

    @Suppress("DEPRECATION")
    private fun signingSha256(ctx: Context): List<String> {
        val pm = ctx.packageManager
        val certs = if (Build.VERSION.SDK_INT >= 28) {
            val info = pm.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            val si = info.signingInfo ?: return emptyList()
            if (si.hasMultipleSigners()) si.apkContentsSigners else si.signingCertificateHistory
        } else {
            pm.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNATURES).signatures
        } ?: return emptyList()
        val md = MessageDigest.getInstance("SHA-256")
        return certs.map { c -> md.digest(c.toByteArray()).joinToString("") { "%02X".format(it) } }
    }
}
