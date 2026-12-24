package com.zenvex.online.game

import android.content.Context
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.mutableStateOf
import com.zenvex.online.net.Supa
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Random
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import org.json.JSONArray
import org.json.JSONObject

/**
 * Uygulama boyunca yaşayan tek oyun oturumu. Lobi ekranları ve oyun aynı Rust nesnesini kullanır.
 * Tüm Native çağrıları [lock] altında yapılır.
 */
object GameSession {
    val lock = Any()
    @Volatile var handle: Long = 0L
        private set
    private lateinit var appCtx: Context
    const val WORLD_SEED = 20261017L
    /** Seçili sunucu (her sunucunun ayrı kaydı ve ayrı çevrimiçi dünyası var) */
    val server = mutableStateOf(SERVERS[0])
    private var groundSize = 0
    private var groundPx: IntArray? = null
    @Volatile private var lastCloud = 0L

    /** Gün indeksi (günlük görevler için) */
    /** Gün numarası: Türkiye saatiyle gece yarısı değişir (sunucu saatiyle düzeltilmiş). Haftalık görevler Pazartesi yenilenir. */
    private fun today(): Int = ((Pass.now() + 3 * 3_600_000L) / 86_400_000L).toInt()

    /** Oyun açıkken gece yarısı geçildiyse günlük görevler yenilenir (gün artmadıysa çekirdek bir şey yapmaz) */
    fun syncDay() { cmdNoSave("set_day", "day" to today()) }

    private fun saveFile(id: String) = File(appCtx.filesDir, "save_$id.json")

    fun init(ctx: Context) {
        if (handle != 0L) return
        appCtx = ctx.applicationContext
        // eski tek kayıt → Normal #1
        val old = File(ctx.filesDir, "save_v2.json")
        if (old.exists() && !saveFile("n1").exists()) old.renameTo(saveFile("n1"))
        if (Mode.online) server.value = serverById(ctx.getSharedPreferences("account", Context.MODE_PRIVATE).getString("server", "n1") ?: "n1")
        else openLocalState(ctx)
        val sid = server.value.id
        open(readLocal(sid))
        // zemin dokuları (14 görsel) arka planda çözülür: açılışta ana iş parçacığı beklemesin; oyuna girmeden [awaitTextures] bekler
        textures = Thread({
            loadGroundTextures()
            synchronized(lock) { groundPx?.let { if (handle != 0L) Native.setTextures(handle, groundSize, it) } }
        }, "zx-ground").apply { isDaemon = true; start() }
    }

    /**
     * Çevrimdışı oyunun kaydını hazırlar (arka plan bildirim işçisi de çağırır). Telefonda çevrimiçi oyunun son kaydı duruyorsa
     * ilk açılışta oradan devam edilir; asıl dosyaya dokunulmaz.
     */
    fun openLocalState(ctx: Context) {
        appCtx = ctx.applicationContext
        val f = saveFile(LocalServer.SERVER)
        val fresh = !f.exists() && !bakFile(LocalServer.SERVER).exists()
        val old = if (fresh) readLocal("n1") else ""
        if (old.isNotEmpty()) quiet { f.writeText(old) }
        LocalServer.init(appCtx.filesDir, readLocal(LocalServer.SERVER))
        if (old.isNotEmpty()) LocalServer.adopt(old)
    }

    private var textures: Thread? = null
    /** Zemin dokuları hazır olana dek bekler (arka plan iş parçacığında çağrılır) */
    fun awaitTextures() { quiet { textures?.join(15_000) } }

    /** Ekran görüntüsü testleri (JVM, layoutlib): dosya/hesap olmadan yeni bir oyun açar. */
    internal fun initPreview(ctx: Context, save: String = "") {
        appCtx = ctx.applicationContext ?: ctx
        if (groundPx == null) loadGroundTextures()
        open(save)
    }

    fun prefs(): android.content.SharedPreferences = appCtx.getSharedPreferences("account", Context.MODE_PRIVATE)

    private fun bakFile(id: String) = File(appCtx.filesDir, "save_$id.json.bak")

    /** Kayıt metni. Dosya yarım kaldıysa ya da bozulduysa bir önceki sağlam kayıt okunur (tek oyunculuda tek kopya telefondadır). */
    internal fun readLocal(id: String): String {
        for (f in listOf(saveFile(id), bakFile(id))) {
            val s = runCatching { f.readText() }.getOrDefault("")
            if (s.isNotEmpty() && runCatching { JSONObject(s).has("level") }.getOrDefault(false)) return s
        }
        return ""
    }

    private fun open(save: String) {
        synchronized(lock) {
            if (handle != 0L) Native.destroy(handle)
            handle = Native.create(WORLD_SEED, save, today())
            groundPx?.let { Native.setTextures(handle, groundSize, it) }
            regionPx?.let { Native.setRegionTextures(handle, regionArea, groundSize, it) }
            Native.command(handle, JSONObject().put("cmd", "set_rules").put("hardcore", server.value.hardcore).put("solo", !Mode.online).toString())
            if (Account.name.value.isNotEmpty()) Native.command(handle, JSONObject().put("cmd", "set_name").put("name", Account.name.value).toString())
            // hile komutları yalnız sunucunun yönetici dediği hesapta (ve hata ayıklama gösteriminde) açılır
            Native.command(handle, JSONObject().put("cmd", "set_admin").put("on", Account.admin.value || com.zenvex.online.ui.Demo.on).toString())
        }
        quiet { Skins.refresh() }
    }

    /**
     * Sunucu değiştirir: mevcut kaydı yazar, yeni sunucunun kaydını (bulut daha ileriyse buluttan) yükler.
     * Ağ beklediği için arka planda çalışır; [done] ana iş parçacığında çağrılır.
     */
    fun switchServer(s: GameServer, done: () -> Unit) {
        save()
        server.value = s
        if (Mode.online) appCtx.getSharedPreferences("account", Context.MODE_PRIVATE).edit().putString("server", s.id).apply()
        Thread {
            // lobide gösterim: buluttaki kayıt (yoksa cihazdaki önbellek); oyunda her zaman oturumla gelen sunucu kaydı kullanılır
            val data = Account.loadCloudSync(s.id) ?: readLocal(s.id)
            open(data)
            android.os.Handler(android.os.Looper.getMainLooper()).post(done)
        }.start()
    }

    /** Hesap değişince (giriş/kayıt) mevcut sunucuyu yeniden yükler. */
    fun reload(done: () -> Unit) = switchServer(server.value, done)

    private var regionArea = -1
    private var regionPx: IntArray? = null

    /** Bölgenin kendi zemini: Assets/Ground/<Bölge>.webp, alt alta dört doku (ana, ikinci, yol, boşluk); ışınlanınca bir kez yüklenir */
    fun setRegion(area: Int, id: String) {
        if (area == regionArea || groundSize == 0) return
        val bmp = runCatching { appCtx.assets.open("Ground/${AssetName.of(id)}.webp").use { BitmapFactory.decodeStream(it) } }.getOrNull() ?: return
        if (bmp.width != groundSize || bmp.height != groundSize * 4) { bmp.recycle(); return }
        val px = IntArray(bmp.width * bmp.height)
        bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        bmp.recycle()
        regionArea = area
        regionPx = px
        synchronized(lock) { if (handle != 0L) Native.setRegionTextures(handle, area, groundSize, px) }
    }

    private fun loadGroundTextures() {
        // alt alta 14 doku; sıra çekirdektekiyle aynı: çimen, koyu çimen, kuru çimen, toprak, çakıl, asfalt, kaldırım,
        // beton, çamur, karlı iskele, kül, çöl yolu, bataklık, üs toprağı
        val bmp = runCatching { appCtx.assets.open("Ground/Common.webp").use { BitmapFactory.decodeStream(it) } }.getOrNull() ?: return
        val px = IntArray(bmp.width * bmp.height)
        bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        groundSize = bmp.width
        groundPx = px
        bmp.recycle()
    }

    data class Snap(val level: Int, val data: String, val kills: Int, val xp: Long)

    /** Anlık kayıt (sunucuya giden biçim). */
    fun snapshot(): Snap {
        val (json, level) = synchronized(lock) { Native.saveJson(handle) to Native.hud(handle, hudTmp).let { hudTmp[Native.LEVEL].toInt() } }
        val p = ui("profile")
        return Snap(level, json, p.optJSONObject("stats")?.optInt("kills") ?: 0, p.optLong("xp_total"))
    }

    /**
     * Kayıt: cihazda önbellek dosyası (yalnız lobide gösterim için) + oturum açıksa sunucuya imzalı kayıt (30 sn'de bir ya da [cloud]).
     * Sunucu kaydı reddederse oyun sunucudaki son geçerli kayda döner.
     */
    /** [done]: yalnız bulut kaydı denendiğinde, sunucu kabul ettiyse true (satın alma gibi akışlar önce kaydı bekler). */
    private val writer = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "zx-save").apply { isDaemon = true } }
    private var lastBak = 0L
    private val pendingWrite = java.util.concurrent.atomic.AtomicReference<Pair<File, String>?>(null)

    /** Bekleyen dosya yazımını bitirir (uygulama arka plana geçerken; en çok 1 sn beklenir) */
    fun flush() { quiet { writer.submit {}.get(1, java.util.concurrent.TimeUnit.SECONDS) } }

    private var lastSaveWarn = -60_000L

    fun save(cloud: Boolean = false, done: ((Boolean) -> Unit)? = null) {
        if (handle == 0L) { done?.invoke(false); return }
        val snap = snapshot()
        val f = saveFile(server.value.id)
        // dosya yazımı arka planda (arayüz iş parçacığında disk beklenmez); art arda kayıtlarda yalnız en sonuncusu yazılır
        pendingWrite.set(f to snap.data)
        writer.execute {
            val job = pendingWrite.getAndSet(null) ?: return@execute
            try {
                val f = job.first
                val tmp = File(f.parentFile, f.name + ".tmp")
                tmp.outputStream().use { it.write(job.second.toByteArray()); if (!Mode.online) it.fd.sync() }
                val now = android.os.SystemClock.elapsedRealtime()
                if (f.exists() && (lastBak == 0L || now - lastBak > 60_000)) { lastBak = now; f.copyTo(File(f.parentFile, f.name + ".bak"), overwrite = true) }
                check(tmp.renameTo(f))
            } catch (e: Exception) {
                // sessizce kaybolmasın: oyuncu yer açabilsin (dakikada en çok bir uyarı)
                android.util.Log.e("zenvex", "save", e)
                val t = android.os.SystemClock.elapsedRealtime()
                if (t - lastSaveWarn > 60_000) { lastSaveWarn = t; com.zenvex.online.ui.Toaster.show("Kayıt yazılamadı. Telefonda boş yer aç.", false) }
            }
        }
        val now = System.currentTimeMillis()
        if (Session.state.value != Session.State.Off && (cloud || now - lastCloud > 30_000)) {
            lastCloud = now
            Account.levels[server.value.id] = snap.level
            Session.save(snap.level, snap.data, snap.kills, snap.xp, { data, msg ->
                openFromServer(data)
                com.zenvex.online.ui.Toaster.show(msg, false)
            }, done)
        } else done?.invoke(false)
    }

    /** Oturum açılınca: oyun sunucudaki kayıttan başlar (boşsa yeni karakter). */
    fun openFromServer(data: String) {
        open(data)
        if (Mode.online) quiet { saveFile(server.value.id).writeText(data) }   // çevrimdışında kayıt zaten bu dosyadan geldi
    }

    /** Komut (kayıt tetiklemeden): takas gibi kaydı kendisi yöneten akışlar için. */
    fun cmdNoSave(name: String, vararg kv: Pair<String, Any>): Reply {
        val o = JSONObject().put("cmd", name)
        for ((k, v) in kv) o.put(k, v)
        val r = runCatching { JSONObject(synchronized(lock) { Native.command(handle, o.toString()) }) }.getOrNull() ?: return Reply(false, "Hata")
        return Reply(r.optBoolean("ok"), r.optString("msg"))
    }
    private val hudTmp = FloatArray(Native.HUD_SIZE)

    /** Bu sunucudaki ilerlemeyi siler: önce sunucuda, sonra cihazda. */
    fun resetSave() {
        if (Account.loggedIn) com.zenvex.online.net.Supa.bg {
            quiet { com.zenvex.online.net.Supa.rpcSync("zx_char_reset", Account.authJson().put("p_server", server.value.id)) }
        }
        synchronized(lock) { Native.command(handle, """{"cmd":"reset_progress"}""") }
        save()
    }

    fun hud(out: FloatArray = FloatArray(Native.HUD_SIZE)): FloatArray {
        synchronized(lock) { if (handle != 0L) Native.hud(handle, out) }
        return out
    }

    fun ui(kind: String): JSONObject =
        runCatching { JSONObject(uiRaw(kind)) }.getOrDefault(JSONObject())

    /** Ham JSON metni (değişmediyse çözümlemeyi atlamak için) */
    fun uiRaw(kind: String): String = runCatching { synchronized(lock) { Native.uiJson(handle, kind) } }.getOrDefault("{}")

    data class Reply(val ok: Boolean, val msg: String)

    fun cmd(json: JSONObject): Reply {
        val r = runCatching { JSONObject(synchronized(lock) { Native.command(handle, json.toString()) }) }.getOrNull()
            ?: return Reply(false, "Hata")
        val rep = Reply(r.optBoolean("ok"), r.optString("msg"))
        if (rep.ok) save()
        return rep
    }

    fun cmd(name: String, vararg kv: Pair<String, Any>): Reply {
        val o = JSONObject().put("cmd", name)
        for ((k, v) in kv) o.put(k, v)
        return cmd(o)
    }

    fun world(): JSONObject = JSONObject(synchronized(lock) { Native.worldJson(handle) })
}

/**
 * Çevrimiçi oyun oturumu. Oyun yalnız geçerli bir sunucu oturumuyla oynanır:
 *  - Giriş: zx_session_start (bakım, yasak, cihaz yasağı ve güvenlik kontrolü; eski cihazdaki oturum düşer).
 *    Oyun kaydı her zaman sunucudan gelir; cihazdaki dosya yalnız lobide gösterim içindir.
 *  - Nabız (15 sn): bağlantı 30 sn yoksa oyun durur ("Bağlantı Koptu"), 90 sn yoksa lobiye dönülür.
 *  - Kayıt: zx_save3, sıra numarası + HMAC-SHA256 imza (oturum sırrı). Sunucu altın/elmas/seviye sıçramasını reddeder
 *    ve son geçerli kaydı geri yollar; oyun o kayda döner.
 */
object Session {
    enum class State { Off, Starting, Live, Lost }

    val state = mutableStateOf(State.Off)
    /** Lobiye atılma nedeni (başka cihaz, bakım, yasak, bağlantı) — lobi gösterir */
    val kicked = mutableStateOf<String?>(null)
    @Volatile var sid = ""
        private set
    @Volatile private var secret = ""
    @Volatile private var seq = 0L
    /** Oyunda geçen simülasyon süresi (sn): hız hilesi kontrolü için sunucuya gider */
    @Volatile var simTime = 0.0
    @Volatile private var lastOk = 0L
    @Volatile private var fails = 0
    private val main = Handler(Looper.getMainLooper())
    private var beatThread: Thread? = null

    /** Uygulama arka planda mı: arka plandayken nabız gecikse de oturum atılmaz (Android ağı uyutur) */
    @Volatile var background = false
        private set
    @Volatile private var bgSince = 0L
    /**
     * V21: arka planda bu süre kalınırsa bağlantı kopar (sayaç; anında değil). Süre dolmadan dönülürse oyun kaldığı yerden sürer.
     * Kopan oturuma yeniden girince oyuncu başlangıç ormanında (kamp) doğar; kaldığı yere ışınlanmak istismar olurdu.
     */
    const val BG_LIMIT_MS = 30_000L
    private const val PREFS = "zx_session"
    private var appCtx: Context? = null
    private val bgKick = Runnable {
        if (background && sid.isNotEmpty() && state.value != State.Off) {
            markLost(true)
            kick("Uygulama 30 saniyeden uzun arka planda kaldı, bağlantı koptu")
        }
    }

    private fun markLost(v: Boolean) {
        appCtx?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.putBoolean("lost", v)?.apply()
    }

    /** Bağlantı kopmuştu mu (bir kez okunur): oyuna girince kampa ışınlanmak için */
    fun takeLost(ctx: Context): Boolean {
        val p = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val lost = p.getBoolean("lost", false)
        if (lost) p.edit().putBoolean("lost", false).apply()
        return lost
    }

    /** Uygulama arka plana geçti (MainActivity.onStop): kayıt zaten onPause'da gider; 30 sn sayacı başlar */
    fun onBackground() {
        if (!Mode.online) return   // tek oyunculu: oyun yalnız durur, dönünce kaldığı yerden sürer
        background = true
        bgSince = SystemClock.elapsedRealtime()
        if (sid.isNotEmpty()) { main.removeCallbacks(bgKick); main.postDelayed(bgKick, BG_LIMIT_MS) }
    }

    /**
     * Uygulama öne geldi: oturum açıksa hemen nabız atılır (sunucu oturumu tazeler, dünya sessizce devam eder).
     * Çok uzun kalındıysa lobiye dönülür; konum kayıtta olduğu için yeniden girince kaldığın yerden başlarsın.
     */
    fun onForeground() {
        main.removeCallbacks(bgKick)
        if (!background) return
        background = false
        val my = sid
        if (my.isEmpty() || state.value == State.Off) return
        if (SystemClock.elapsedRealtime() - bgSince > BG_LIMIT_MS) { markLost(true); kick("Uzun süre uzaktaydın, bağlantı koptu. Tekrar gir; başlangıç ormanında doğarsın."); return }
        Supa.bg {
            val r = runCatching { Supa.rpcSync("zx_heartbeat", Account.authJson().put("p_sid", my).put("p_game_time", simTime)) }
            main.post { onBeat(my, r) }
        }
    }

    /** Oyun dursun mu (bağlantı yok ya da oturum kapalı) */
    val blocked: Boolean get() = state.value != State.Live

    /** Oturumu açar; başarıda sunucudaki kayıt (boş olabilir) [done]'a gelir, hatada mesaj. */
    fun start(ctx: Context, server: String, done: (data: String?, err: String?) -> Unit) {
        appCtx = ctx.applicationContext
        if (!Account.loggedIn) { done(null, "Önce hesabına gir"); return }
        if (!Legal.noticeSeen.value || Legal.termsNeeded.value) { done(null, "Önce bilgilendirme metnini ve Kullanım Şartları'nı onayla"); return }
        state.value = State.Starting
        kicked.value = null
        Supa.bg {
            val r = runCatching {
                val dev = if (Mode.online) Guard.report(ctx) else JSONObject()
                JSONObject(Supa.rpcSync("zx_session_start", Account.authJson().put("p_server", server).put("p_device", dev)))
            }
            main.post {
                r.onSuccess { o ->
                    sid = o.optString("sid"); secret = o.optString("secret"); seq = 0; simTime = 0.0
                    lastOk = SystemClock.elapsedRealtime(); fails = 0
                    state.value = State.Live
                    startBeat()
                    done(o.optString("data"), null)
                }.onFailure { e ->
                    state.value = State.Off
                    val m = e.message.orEmpty()
                    Account.checkBan(m)
                    if (m.startsWith("BAKIM|")) com.zenvex.online.ui.Gate.poll()
                    done(null, friendly(m))
                }
            }
        }
    }

    internal fun friendly(m: String) = when {
        m.startsWith("BAKIM|") -> "Sunucu bakımda"
        m.startsWith("OTURUM|") -> m.substringAfter("OTURUM|")
        m.startsWith("HILE|") -> m.substringAfter("HILE|")
        m.contains("BAN|") -> "Hesabın yasaklı"
        m.contains("ulaşılamadı") -> "İnternet bağlantısı yok"
        else -> m.ifEmpty { "Bağlanılamadı" }
    }

    private fun startBeat() {
        val my = sid
        beatThread?.interrupt()
        beatThread = Thread {
            while (sid == my && !Thread.currentThread().isInterrupted) {
                try { Thread.sleep(15_000) } catch (_: InterruptedException) { break }
                if (sid != my) break
                val r = runCatching {
                    Supa.rpcSync("zx_heartbeat", Account.authJson().put("p_sid", my).put("p_game_time", simTime))
                }
                main.post { onBeat(my, r) }
            }
        }.also { it.isDaemon = true; it.start() }
    }

    private fun onBeat(my: String, r: Result<String>) {
        if (sid != my) return
        r.onSuccess { body ->
            lastOk = SystemClock.elapsedRealtime(); fails = 0
            if (state.value == State.Lost) com.zenvex.online.ui.Toaster.show("Bağlantı Geri Geldi")
            state.value = State.Live
            runCatching { JSONObject(body) }.getOrNull()?.let { o ->
                if (!o.isNull("trade")) Trade.claimPending(o.optLong("trade"))
                // posta rozeti oyundayken de güncellensin
                if (o.has("unread")) Account.unread.intValue = o.optInt("unread")
            }
        }.onFailure { e ->
            val m = e.message.orEmpty()
            when {
                m.startsWith("OTURUM|") || m.contains("BAN|") || m.startsWith("BAKIM|") || m.contains("Bu hesap silindi") -> {
                    if (m.startsWith("BAKIM|")) com.zenvex.online.ui.Gate.poll()
                    kick(friendly(m))
                }
                else -> {
                    fails++
                    if (fails >= 2) state.value = State.Lost
                    if (!background && SystemClock.elapsedRealtime() - lastOk > 90_000) { markLost(true); kick("Bağlantı koptu, tekrar gir") }
                }
            }
        }
    }

    fun kick(reason: String) {
        if (state.value == State.Off) return
        end(send = false)
        kicked.value = reason
    }

    /**
     * Yalnız [my] oturumu hâlâ açıksa kapatır. Oyun ekranı kapanırken gecikmeli çağrılır: o arada yeni bir oturum açıldıysa
     * (lobiden hemen tekrar girildiyse) yeni oturuma dokunmaz. Eskiden yeni oturumu kapatıyor, dünya sessizce donuyordu.
     */
    fun endIf(my: String) {
        if (my.isNotEmpty() && sid == my) end()
    }

    /** Oyundan çıkış: oturum kapanır (son kayıt önce gönderilmeli). */
    fun end(send: Boolean = true) {
        val my = sid
        sid = ""; secret = ""
        beatThread?.interrupt(); beatThread = null
        state.value = State.Off
        if (send && my.isNotEmpty()) Supa.bg { quiet { Supa.rpcSync("zx_session_end", Account.authJson().put("p_sid", my)) } }
    }

    /**
     * Oyun sunucusu (Rust/Server) kimlik mesajı: oturum numarası ve oturum sırrıyla imzalanmış zaman damgası.
     * Sır cihazdan çıkmaz; sunucu aynı sırrı Supabase'den (zx_net_auth) alıp imzayı karşılaştırır.
     */
    fun netHello(server: String, meta: JSONObject?): JSONObject? {
        val my = sid; val sec = secret
        if (my.isEmpty() || sec.isEmpty()) return null
        val acc = Account.id.value
        val ts = Pass.now()
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(sec.toByteArray(), "HmacSHA256"))
        val sig = mac.doFinal("net:$acc:$my:$ts".toByteArray()).joinToString("") { "%02x".format(it) }
        return JSONObject().put("t", "hello").put("acc", acc).put("sid", my).put("ts", ts).put("sig", sig).put("server", server)
            .put("meta", meta ?: JSONObject())
    }

    private fun sign(seq: Long, data: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret.toByteArray(), "HmacSHA256"))
        return mac.doFinal("$seq:$data".toByteArray()).joinToString("") { "%02x".format(it) }
    }

    /** İmzalı kayıt argümanları (takas da kullanır). */
    @Synchronized
    fun signedSave(level: Int, data: String, kills: Int, xp: Long): JSONObject {
        seq++
        return Account.authJson().put("p_sid", sid).put("p_seq", seq).put("p_sig", sign(seq, data))
            .put("p_level", level).put("p_data", data).put("p_kills", kills).put("p_xp", xp)
    }

    /**
     * Kaydı sunucuya yollar (arka planda). Sunucu reddedip son geçerli kaydı dönerse [rollback] ana iş parçacığında çağrılır.
     */
    fun save(level: Int, data: String, kills: Int, xp: Long, rollback: (String, String) -> Unit, done: ((Boolean) -> Unit)? = null) {
        if (state.value == State.Off || sid.isEmpty()) { done?.invoke(false); return }
        val args = signedSave(level, data, kills, xp)
        Supa.bg {
            val r = runCatching { JSONObject(Supa.rpcSync("zx_save3", args)) }
            val ok = r.getOrNull()?.optBoolean("ok", true) == true
            if (done != null) main.post { done(ok) }
            r.onSuccess { o ->
                if (!o.optBoolean("ok", true) && o.has("rollback")) main.post { rollback(o.optString("rollback"), o.optString("msg")) }
            }.onFailure { e ->
                val m = e.message.orEmpty()
                if (m.startsWith("OTURUM|") || m.contains("BAN|") || m.startsWith("BAKIM|") || m.startsWith("HILE|")) main.post { kick(friendly(m)) }
            }
        }
    }
}

/** Rust çekirdeği (Rust/Bridge). Tüm çağrılar GameSession.lock altında yapılmalı. */
object Native {
    init {
        System.loadLibrary("zenvex")
    }

    /** Çizim listesi kaydı uzunluğu (rust game::STRIDE) */
    const val STRIDE = 12
    const val D_STATIC = 0
    const val D_HUMAN = 1
    const val D_ZOMBIE = 2
    const val D_DROP = 3
    const val D_PROJ = 4
    const val D_VEHICLE = 5
    const val D_DRONE = 6
    const val D_AREA = 7

    // HUD dizisi (rust draw.rs hud())
    const val HUD_SIZE = 43
    const val HP = 0; const val MAXHP = 1; const val ST = 2; const val MAXST = 3
    const val XP = 4; const val XPNEXT = 5; const val LEVEL = 6; const val POINTS = 7
    const val GOLD = 8; const val KILLS = 9; const val PX = 10; const val PY = 11
    const val DEAD = 12; const val SHIELD = 13; const val LIGHT = 14; const val WEAPON = 15
    const val MAG = 16; const val AMMO = 17; const val RELOADING = 18; const val ABILITY_CD = 19
    const val CHARACTER = 20; const val CHAR_LEVEL = 21; const val NEAR_VEHICLE = 22; const val NEAR_MERCHANT = 23
    const val NEAR_BENCH = 24; const val IN_VEHICLE = 25; const val FUEL = 26; const val VEHICLE_HP = 27
    const val BOSS_HP = 28; const val BOSS_MAX = 29; const val POISON = 30; const val ZONE = 31
    const val SPEED_T = 32; const val POWER_T = 33; const val HEAL_T = 34; const val POT_CD0 = 35
    const val FOOD_T = 38; const val ENERGY_T = 39
    /** PvP bölgesi (üs çevresi, Askerî Bölge, Donmuş Liman) */
    const val PVP = 40
    /** Alet kademesi: 0 yok, 1 taş, 2 demir (balta, kazma) */
    const val TOOL_AXE = 41; const val TOOL_PICK = 42

    const val REMOTE_STRIDE = 10

    external fun create(seed: Long, save: String, day: Int): Long
    external fun destroy(h: Long)
    external fun worldJson(h: Long): String
    external fun uiJson(h: Long, kind: String): String
    external fun command(h: Long, json: String): String
    external fun step(h: Long, dt: Float, input: FloatArray)
    external fun drawList(h: Long, view: FloatArray, out: FloatArray): Int
    external fun hud(h: Long, out: FloatArray)
    external fun radar(h: Long, out: FloatArray): Int
    external fun events(h: Long): String
    external fun saveJson(h: Long): String
    external fun setTextures(h: Long, size: Int, pixels: IntArray)
    /** V13 bulunulan bölgenin zemin dokuları (ana, ikinci, yol, boşluk) */
    external fun setRegionTextures(h: Long, area: Int, size: Int, pixels: IntArray)
    external fun renderChunk(h: Long, x0: Float, y0: Float, size: Int, out: IntArray): Int
    external fun minimap(h: Long, n: Int, out: IntArray)
    /** V15 gerçek harita: bölge zemini küçük ölçekte (0: dokular hazır değil) */
    external fun renderRegion(h: Long, x0: Float, y0: Float, step: Float, w: Int, hh: Int, out: IntArray): Int
    /** V15 gerçek harita: dikdörtgendeki sabit nesneler [sprite, x, y, tür] × n */
    external fun regionStatics(h: Long, x0: Float, y0: Float, x1: Float, y1: Float, out: FloatArray): Int
    external fun setRemotes(h: Long, data: FloatArray, count: Int)
    external fun localState(h: Long, out: FloatArray)
    external fun netSnapshot(h: Long, out: FloatArray): Int
    external fun netApply(h: Long, data: FloatArray, count: Int)

    // ---- 3B çizici (Rust/Models): yalnız Model3D iş parçacığından
    /** Model yükler (.zxm baytları + doku ARGB); 1 = başarılı */
    external fun r3dLoad(name: String, zxm: ByteArray, tw: Int, th: Int, argb: IntArray): Int
    /** Modelin normal haritası (isteğe bağlı, r3dLoad'dan sonra) */
    external fun r3dNormal(name: String, tw: Int, th: Int, argb: IntArray): Int
    /** Karakter karesi. p: [anim, t, period, yaw, pitch, scale, ssaa (çarpan 1-3), flags]; info: [w, h, ax, ay, nokta…]; dönüş piksel sayısı, eksi = dizi küçük */
    external fun r3dActor(ch: String, weapon: String, p: FloatArray, out: IntArray, info: FloatArray): Int
    /** Araç karesi. p: [yaw, pitch, scale, wheel, bounce, tilt, rider_t, ssaa (1-3)] */
    external fun r3dVehicle(name: String, rider: String, p: FloatArray, out: IntArray, info: FloatArray): Int
}

/**
 * Oyunun çalışma biçimi. Çevrimiçi kapalıyken (Backend.properties ONLINE=false) hesap, internet ve sunucu gerekmez:
 * sunucunun yanıtladığı her şeyi [LocalServer] telefonda yanıtlar, başka oyuncu isteyen ekranlar gösterilmez (Documents/Technical_Guide.md).
 */
object Mode {
    /** yalnız testler: iki biçimin ekranları aynı derlemede denenir */
    @Volatile internal var force: Boolean? = null
    val online: Boolean get() = force ?: com.zenvex.online.BuildConfig.ONLINE
}

/**
 * Çevrimdışı oyunun "sunucusu": çevrimiçi sürümde veritabanının yanıtladığı `zx_*` sorularını telefonda yanıtlar. İstemci
 * kodu iki biçimde de aynıdır ([com.zenvex.online.net.Supa.rpcSync] isteği buraya yollar). Kurallar Database/Schema.sql
 * içindeki asıllarıyla aynıdır; tek oyuncuda anlamı değişenler (üs sahipliği, etkinlik sırası) Documents/Technical_Guide.md'te yazılıdır.
 *
 * Durum `yerel.json` dosyasında durur; oyuncunun ilerlemesi (seviye, çanta, altın…) oyun kaydındadır, burada tekrarlanmaz.
 */
object LocalServer {
    /** Tek oyunculu dünyanın sunucu kimliği: kayıt dosyası save_yerel.json */
    const val SERVER = "yerel"
    const val ID = 1L

    class Refuse(msg: String) : Exception(msg)

    private const val MIN = 60_000L
    private const val DAY = 86_400_000L
    private val TR: ZoneOffset = ZoneOffset.ofHours(3)

    internal var clock: () -> Long = System::currentTimeMillis
    internal var rnd = Random()
    /** telefondaki oyun kaydı (bekleyen yazım bittikten sonra) */
    internal var readSave: () -> String = { GameSession.flush(); GameSession.readLocal(SERVER) }
    private var file: File? = null
    private var st = JSONObject()
    /** oyunun son kaydı: ödül denetimleri (seviye, altın, bilet XP'si) buradan okunur */
    @Volatile private var save = JSONObject()

    @Synchronized fun init(dir: File, saveText: String) {
        val f = File(dir, "yerel.json")
        file = f
        st = read(f) ?: read(File(dir, "yerel.json.bak")) ?: JSONObject()
        save = runCatching { JSONObject(saveText) }.getOrDefault(JSONObject())
    }

    private fun read(f: File) = runCatching { JSONObject(f.readText()) }.getOrNull()

    /** Çevrimiçi kaydın telefondaki kopyasıyla başlanıyor: o kayda daha önce verilmiş olanlar yeniden verilmez */
    @Synchronized fun adopt(saveText: String) {
        val o = runCatching { JSONObject(saveText) }.getOrNull() ?: return
        save = o
        st.put("level_gems", o.optInt("level", 1))
        st.put("skins", o.optJSONArray("cosmetics") ?: JSONArray())
        persist()
    }

    private fun persist() {
        val f = file ?: return
        quiet {
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.outputStream().use { it.write(st.toString().toByteArray()); it.fd.sync() }
            if (f.exists()) f.copyTo(File(f.parentFile, f.name + ".bak"), overwrite = true)
            tmp.renameTo(f)
        }
    }

    // ------------------------------------------------------------------ durum yardımcıları
    private fun arr(k: String): JSONArray = st.optJSONArray(k) ?: JSONArray().also { st.put(k, it) }
    private fun obj(k: String): JSONObject = st.optJSONObject(k) ?: JSONObject().also { st.put(k, it) }
    private fun JSONArray.objs() = (0 until length()).mapNotNull { optJSONObject(it) }
    private fun JSONArray.has(s: String) = (0 until length()).any { optString(it) == s }
    private fun JSONObject.at(k: String, i: Int) = optJSONArray(k)?.optLong(i) ?: 0L

    private val level get() = save.optInt("level", 1).coerceAtLeast(1)

    // ------------------------------------------------------------------ istekler
    /** [fn] için sunucunun döneceği gövde (ham JSON); reddedilirse [Refuse]. */
    @Synchronized fun call(fn: String, a: JSONObject): String {
        val now = clock()
        return when (fn) {
            "zx_register" -> {
                st.put("name", name(a.optString("p_name")))
                st.put("since", now)
                // ilk giriş: içinde bulunulan ay duyurulmaz, postada karşılama hediyesi bekler
                arr("announced").put("s" + monthKey(now))
                mail(now, "Zenvex", "Hayatta Kalanlara Hoş Geldin", "Kampa ulaştın. Yola çıkmadan önce şunları çantana al; ödüllerin ve duyuruların hep bu kutuya gelir.",
                    "reward", items = listOf("medkit" to 2, "food" to 3))
                persist(); profile(now).put("key", "YEREL").toString()
            }
            "zx_login", "zx_profile_view" -> profile(now).toString()
            "zx_rename" -> { st.put("name", name(a.optString("p_name"))); persist(); profile(now).toString() }
            "zx_profile_set" -> { setFrame(a.optString("p_frame"), a.optInt("p_avatar"), now); profile(now).toString() }
            "zx_photo_set" -> { st.put("photo", a.optString("p_photo")); persist(); profile(now).toString() }
            "zx_title_set" -> { setTitle(a.optString("p_kind"), now); profile(now).toString() }
            "zx_photos" -> "[]"

            "zx_session_start" -> {
                val data = readSave()
                save = runCatching { JSONObject(data) }.getOrDefault(JSONObject())
                tick(now)
                // her giriş kendi numarasını alır: önceki ekranın gecikmeli kapanışı yeni oyunu kapatmasın
                JSONObject().put("sid", "yerel-$now").put("secret", "yerel").put("data", data).toString()
            }
            "zx_heartbeat" -> { tick(now); JSONObject().put("ok", true).put("time", now).put("unread", unread(now)).put("trade", JSONObject.NULL).toString() }
            "zx_session_end" -> "true"
            "zx_save3" -> { quiet { save = JSONObject(a.optString("p_data")) }; """{"ok":true}""" }
            "zx_load" -> JSONObject.quote(readSave())
            "zx_char_reset" -> { reset(); "true" }

            "zx_mail_list" -> { tick(now); mailList(now).toString() }
            "zx_mail_claim" -> mailClaim(a.optLong("p_mail")).toString()
            "zx_mail_favorite" -> { mailOf(a.optLong("p_mail")).put("favorite", a.optBoolean("p_on")); persist(); "true" }
            "zx_mail_remove" -> { val id = a.optLong("p_mail"); drop("mail") { it.optLong("id") == id }; persist(); "true" }
            "zx_notify" -> notify(now, a.optLong("p_since")).toString()

            "zx_pass_state" -> { tick(now); passState(now).toString() }
            "zx_pass_claim" -> passClaim(a.optInt("p_tier"), a.optBoolean("p_premium"), now).toString()
            "zx_skins" -> JSONObject().put("owned", arr("skins")).put("pity", 50).toString()
            "zx_level_gems" -> levelGems().toString()
            "zx_char_pull" -> charPull(a.optInt("p_count")).toString()

            "zx_event_current" -> { tick(now); eventCurrent(now).toString() }
            "zx_event_board" -> eventBoard(now).toString()
            "zx_event_score" -> eventScore(a.optInt("p_points"), now).toString()
            "zx_expired_items" -> expired(now).toString()

            "zx_vehicle_order" -> vehicleOrder(a.optInt("p_kind"), now).toString()
            "zx_vehicle_orders" -> { deliver(now); JSONArray(arr("orders").objs()).toString() }

            "zx_bases" -> { basesTick(now); bases(now).toString() }
            "zx_base_capture" -> { capture(a.optInt("p_base", -1), now); bases(now).toString() }
            else -> throw Refuse("Bu bölüm çevrimiçi sürümle açılacak")
        }
    }

    // ------------------------------------------------------------------ profil
    private fun name(raw: String): String {
        val n = raw.trim().filter { !it.isISOControl() }
        if (n.length !in 3..16) throw Refuse("İsim 3-16 harf olmalı")
        return n
    }

    private fun frames(): JSONArray {
        val out = JSONArray()
        for (l in intArrayOf(10, 25, 50)) if (level >= l) out.put("lv$l")
        val own = arr("frames")
        for (i in 0 until own.length()) out.put(own.optString(i))
        return out
    }

    private fun titles(now: Long) = JSONArray(arr("titles").objs().filter { it.optLong("until") > now })

    private fun profile(now: Long): JSONObject {
        val ev = save.optJSONObject("ev") ?: JSONObject()
        val kind = st.optString("title")
        return JSONObject().put("id", ID).put("name", st.optString("name")).put("admin", false)
            .put("avatar", st.optInt("avatar", 0)).put("frame", st.optString("frame")).put("photo", st.optString("photo"))
            .put("vip", false).put("clan", JSONObject.NULL).put("chars", JSONObject().put(SERVER, level))
            .put("level", level).put("kills", save.optLong("kills")).put("tags", JSONArray())
            .put("title", titles(now).objs().firstOrNull { it.optString("kind") == kind } ?: JSONObject.NULL)
            .put("titles", titles(now)).put("frames", frames())
            .put("hours", (save.optDouble("play_time", 0.0) / 3600).toLong()).put("unread", unread(now)).put("google", false)
            .put("stats", JSONObject().put("titan", save.at("kills_by", 7)).put("soldiers", ev.optLong("soldier_kills"))
                .put("bases", ev.optLong("base_caps")).put("dog", ev.optLong("dog_kills")).put("crafted", save.optLong("crafted")))
    }

    private fun setFrame(f: String, avatar: Int, now: Long) {
        if (avatar !in 0..63) throw Refuse("Geçersiz fotoğraf")
        if (f.isNotEmpty() && !frames().has(f)) throw Refuse(when (f) {
            "lv10" -> "10. seviyede açılır"; "lv25" -> "25. seviyede açılır"; "lv50" -> "50. seviyede açılır"
            "blood" -> "Kan Ayı etkinliğinin ikinci hedefinde açılır"
            else -> "Bu çerçeve henüz açık değil"
        })
        st.put("avatar", avatar).put("frame", f); persist()
    }

    private fun setTitle(kind: String, now: Long) {
        if (kind.isNotEmpty() && titles(now).objs().none { it.optString("kind") == kind }) throw Refuse("Bu unvan sende yok")
        st.put("title", kind); persist()
    }

    /** İlerleme silindi: ad, fotoğraf, kaplama ve unvanlar kalır; karaktere bağlı her şey baştan */
    private fun reset() {
        for (k in listOf("level_gems", "claims", "orders", "bases", "events", "timed")) st.remove(k)
        save = JSONObject(); persist()
    }

    // ------------------------------------------------------------------ posta
    private fun mail(now: Long, from: String, title: String, body: String, kind: String, gems: Int = 0, items: List<Pair<String, Int>> = emptyList()) {
        val id = st.optLong("mail_id") + 1
        st.put("mail_id", id)
        arr("mail").put(JSONObject().put("id", id).put("from", from).put("title", title).put("body", body).put("kind", kind)
            .put("gold", 0).put("xp", 0).put("gems", gems).put("ts", now).put("read", false).put("claimed", false).put("favorite", false)
            .put("items", JSONArray(items.map { JSONObject().put("id", it.first).put("n", it.second) })))
    }

    private inline fun drop(k: String, gone: (JSONObject) -> Boolean) { st.put(k, JSONArray(arr(k).objs().filterNot(gone))) }

    private fun unread(now: Long) = arr("mail").objs().count { !it.optBoolean("read") && live(it, now) }
    private fun live(m: JSONObject, now: Long) = m.optBoolean("favorite") || m.optLong("ts") > now - 30 * DAY

    private fun mailList(now: Long): JSONArray {
        // süresi dolan postalar silinir, en çok 60 posta tutulur (yıldızlılar hep kalır)
        val keep = arr("mail").objs().filter { live(it, now) }.sortedByDescending { it.optLong("id") }
        val list = keep.filterIndexed { i, m -> i < 60 || m.optBoolean("favorite") }
        val out = JSONArray(list.map { m ->
            JSONObject(m.toString()).put("expires", if (m.optBoolean("favorite")) JSONObject.NULL else m.optLong("ts") + 30 * DAY)
        })
        list.forEach { it.put("read", true) }
        st.put("mail", JSONArray(list.reversed())); persist()
        return out
    }

    private fun mailOf(id: Long) = arr("mail").objs().firstOrNull { it.optLong("id") == id } ?: throw Refuse("Posta bulunamadı")

    private fun mailClaim(id: Long): JSONObject {
        val m = mailOf(id)
        if (m.optBoolean("claimed")) throw Refuse("Bu posta zaten alındı")
        m.put("claimed", true); persist()
        return JSONObject().put("gold", m.optInt("gold")).put("gems", m.optInt("gems")).put("xp", m.optInt("xp")).put("items", m.optJSONArray("items") ?: JSONArray())
    }

    private fun notify(now: Long, since: Long): JSONObject {
        tick(now)
        val fresh = arr("mail").objs().filter { it.optLong("ts") > since && !it.optBoolean("read") }.takeLast(5).reversed()
        return JSONObject().put("now", now).put("dms", JSONArray()).put("friends", 0).put("invites", 0)
            .put("mails", JSONArray(fresh.map { m ->
                JSONObject().put("id", m.optLong("id")).put("title", m.optString("title")).put("sender", m.optString("from")).put("kind", m.optString("kind"))
                    .put("gems", m.optInt("gems")).put("gold", m.optInt("gold")).put("items", m.optJSONArray("items")?.length() ?: 0)
            }))
    }

    // ------------------------------------------------------------------ takvim: sezon ve etkinlik (Documents/Game_Guide.md)
    private fun day(now: Long): LocalDate = Instant.ofEpochMilli(now).atOffset(TR).toLocalDate()
    private fun ms(d: LocalDate) = d.atStartOfDay().toInstant(TR).toEpochMilli()
    private fun monthKey(now: Long) = day(now).let { "%d-%02d".format(java.util.Locale.ROOT, it.year, it.monthValue) }

    private val SEASONS = listOf("Buz Kıran", "Kurt Kışı", "Zehir Baharı", "Küllerin Uyanışı", "Demir Yağmuru", "Çöl Fırtınası", "Kızgın Asfalt",
        "Titanların Gazabı", "Hurda Krallığı", "Karanlık Hasat", "Kara Bataklık", "Son Gece")

    private class Season(val id: Int, val name: String, val ends: Long)

    /** 2027'den önce 1. sezon; sonra her ay kendi sezonu (Ocak = 2 … Aralık = 13), sonraki yıllarda aynı sırayla döner */
    private fun season(now: Long): Season {
        val d = day(now)
        if (d.year < 2027) return Season(1, "Sezon 1", ms(LocalDate.of(2027, 1, 1)))
        val m = d.monthValue
        return Season(m + 1, "Sezon ${m + 1}: ${SEASONS[m - 1]}", ms(d.withDayOfMonth(1).plusMonths(1)))
    }

    private class Ev(val key: String, val kind: String, val title: String, val starts: Long, val ends: Long)

    /** Yılda dört etkinlik: ayın 15'i 00:00 – 29'u 00:00 (Türkiye saati) */
    private val EVENTS = mapOf(1 to ("base_storm" to "Üs Fırtınası"), 4 to ("pack_leader" to "Sürü Lideri"),
        7 to ("titan_hunt" to "Titan Avı"), 10 to ("blood_moon" to "Kan Ayı"))

    private fun eventIn(y: Int, m: Int): Ev? = EVENTS[m]?.takeIf { y >= 2027 }?.let { (k, t) ->
        Ev("$y-$m", k, t, ms(LocalDate.of(y, m, 15)), ms(LocalDate.of(y, m, 29)))
    }
    private fun running(now: Long): Ev? = day(now).let { eventIn(it.year, it.monthValue) }?.takeIf { now in it.starts until it.ends }
    private fun upcoming(now: Long): Ev {
        var d = day(now).withDayOfMonth(1)
        while (true) { eventIn(d.year, d.monthValue)?.let { if (it.starts > now) return it }; d = d.plusMonths(1) }
    }

    /** Beş puan hedefi: çevrimiçi sıralamanın ödülleri, kolaydan zora (ilk 100, ilk 10, 3., 2., 1.) */
    private val GOALS = mapOf(
        "base_storm" to intArrayOf(600, 3_000, 8_000, 15_000, 25_000),
        "pack_leader" to intArrayOf(250, 1_000, 2_500, 5_000, 8_000),
        "titan_hunt" to intArrayOf(1_000, 3_000, 8_000, 15_000, 25_000),
        "blood_moon" to intArrayOf(500, 2_500, 7_000, 14_000, 24_000),
    )
    private val RANKS = intArrayOf(100, 10, 3, 2, 1)

    /** zamanı gelen sezon ve etkinlik postaları, hazır araçlar */
    private fun tick(now: Long) {
        if (!st.has("name")) return
        deliver(now)
        val done = arr("announced")
        fun once(k: String, b: () -> Unit) { if (!done.has(k)) { done.put(k); b(); persist() } }
        val s = season(now)
        once("s" + monthKey(now)) {
            if (s.id > 1) mail(now, "Zenvex", "Yeni Sezon Başladı", "${s.name} başladı! Yeni bilet ödülleri, sezon görevleri ve sezona özel kaplamalar seni bekliyor.", "event")
        }
        if (s.ends - now < 3 * DAY) once("w" + monthKey(now)) {
            mail(now, "Zenvex", "Sezon Bitiyor", "${s.name} 3 gün içinde bitiyor. Sezon Bileti ödüllerini almayı unutma: alınmayan ödüller sezonla birlikte kapanır.", "event")
        }
        running(now)?.let { e ->
            once("e" + e.key) {
                val left = ((e.ends - now + DAY - 1) / DAY).toInt()
                mail(now, "Zenvex", "Yeni Etkinlik: ${e.title}", "${e.title} etkinliği başladı ve $left gün sürecek! Puan topla, beş hedefin ödülü postana gelsin.", "event")
            }
        }
    }

    private fun eventCurrent(now: Long): JSONObject {
        val e = running(now) ?: return upcoming(now).let {
            JSONObject().put("active", false).put("next_kind", it.kind).put("next_title", it.title).put("next_starts", it.starts)
        }
        return JSONObject().put("active", true).put("kind", e.kind).put("title", e.title).put("starts", e.starts).put("ends", e.ends)
    }

    private fun eventBoard(now: Long): JSONObject {
        val e = running(now) ?: return JSONObject().put("active", false)
        val my = obj("events").optJSONObject(e.key)
        val given = my?.optInt("given") ?: 0
        return JSONObject().put("active", true).put("kind", e.kind).put("title", e.title).put("ends", e.ends)
            .put("my_score", my?.optLong("score") ?: 0L).put("my_rank", JSONObject.NULL).put("top", JSONArray())
            .put("goals", JSONArray(GOALS.getValue(e.kind).mapIndexed { i, g -> JSONObject().put("score", g).put("rank", RANKS[i]).put("done", i < given) }))
    }

    private fun eventScore(points: Int, now: Long): JSONObject {
        val e = running(now)
        if (e == null || points <= 0) return JSONObject().put("ok", false)
        val all = obj("events")
        val my = all.optJSONObject(e.key) ?: JSONObject().also { all.put(e.key, it) }
        val score = my.optLong("score") + points
        my.put("score", score)
        val goals = GOALS.getValue(e.kind)
        while (my.optInt("given") < goals.size && score >= goals[my.optInt("given")]) {
            val i = my.optInt("given")
            my.put("given", i + 1)
            goalReward(e, goals[i], RANKS[i], now)
        }
        persist()
        return JSONObject().put("ok", true).put("added", points)
    }

    private fun goalReward(e: Ev, goal: Int, rank: Int, now: Long) {
        val pre = when (e.kind) { "base_storm" -> "base"; "pack_leader" -> "pack"; "titan_hunt" -> "titan"; else -> "blood" }
        val title = "${e.title}: Hedef Tamam"
        val body = "${e.title} etkinliğinde ${I18n.num(goal.toLong())} puana ulaştın. Ödülün ekte."
        if (e.kind == "blood_moon" && rank <= 10 && !arr("frames").has("blood")) arr("frames").put("blood")
        when (rank) {
            100 -> mail(now, "Zenvex", title, body, "event", gems = 100, items = listOf("medkit" to 5))
            10 -> mail(now, "Zenvex", title, body, "event", gems = 300, items = listOf("titan_shard" to 5, "potion_power" to 5, "medkit" to 10))
            else -> {
                val item = "ev_${pre}_" + when (rank) { 1 -> "ring"; 2 -> "neck"; else -> "weapon" }
                mail(now, "Zenvex", title, body, "event", gems = when (rank) { 1 -> 1000; 2 -> 700; else -> 500 }, items = listOf(item to 1))
                drop("timed") { it.optString("item") == item }
                arr("timed").put(JSONObject().put("item", item).put("until", now + 30 * DAY))
                // unvan: tek oyuncuda da 30 gün takılır, yüksek hedef öncekinin yerine geçer
                drop("titles") { it.optString("kind") == "ev:${e.kind}" }
                arr("titles").put(JSONObject().put("kind", "ev:${e.kind}").put("rank", rank).put("until", now + 30 * DAY)
                    .put("name", when (rank) { 1 -> "${e.title} Kralı"; 2 -> "${e.title} Şampiyonu"; else -> "${e.title} Savaşçısı" }))
            }
        }
    }

    private fun expired(now: Long): JSONArray {
        val gone = arr("timed").objs().filter { it.optLong("until") <= now }.map { it.optString("item") }
        if (gone.isNotEmpty()) { drop("timed") { it.optLong("until") <= now }; persist() }
        return JSONArray(gone)
    }

    // ------------------------------------------------------------------ sezon bileti
    private fun passState(now: Long): JSONObject {
        val s = season(now)
        return JSONObject().put("season", s.id).put("name", s.name).put("ends", s.ends).put("now", now).put("normal", false).put("elite", false)
    }

    private fun passXp(season: Int, tier: Int): Int {
        val a = tier.coerceAtMost(10) * 1000; val b = (tier.coerceAtMost(20) - 10).coerceAtLeast(0); val c = (tier.coerceAtMost(30) - 20).coerceAtLeast(0)
        return if (season <= 1) a + b * 2000 + c * 5000 else a + b * 1500 + c * 2500
    }

    private fun passClaim(tier: Int, premium: Boolean, now: Long): JSONObject {
        if (premium) throw Refuse("Premium ödüller çevrimiçi sürümle açılacak")
        val gems = when (tier) { 5 -> 15; 10 -> 25; 15 -> 30; 20 -> 35; 25 -> 45; else -> throw Refuse("Bu kademede elmas yok") }
        val s = season(now); val p = save.optJSONObject("pass") ?: JSONObject()
        if (p.optInt("season") != s.id && !(p.optInt("season") == 0 && s.id == 1)) throw Refuse("Yeni sezon başladı, oyuna yeniden gir")
        if (p.optInt("xp") < passXp(s.id, tier)) throw Refuse("Bu kademeye henüz ulaşmadın")
        val key = (if (s.id == 1) "1" else monthKey(now)) + ":$tier"
        if (arr("claims").has(key)) throw Refuse("Zaten alındı")
        arr("claims").put(key); persist()
        return JSONObject().put("ok", true).put("gems", gems)
    }

    // ------------------------------------------------------------------ seviye ödülü, karakter kartı
    private fun levelGems(): JSONObject {
        val from = st.optInt("level_gems", 1).coerceAtLeast(1); val to = level
        if (to <= from) return JSONObject().put("gems", 0)
        val total = (from + 1..to.coerceAtMost(60)).sumOf { l -> when { l <= 10 -> 25; l <= 20 -> 50; l <= 30 -> 100; l <= 40 -> 150; else -> 250 } }
        st.put("level_gems", to); persist()
        return JSONObject().put("gems", total).put("from", from).put("to", to)
    }

    private fun charPull(n: Int): JSONObject {
        if (n != 1 && n != 10) throw Refuse("Geçersiz adet")
        val cost = if (n == 10) 20_000 else 2_500
        if (save.optLong("gold") < cost) throw Refuse("Yetersiz altın ($cost gerekli)")
        val have = LongArray(4) { save.at("char_cards", it) }
        if (have[0] == 0L) have[0] = 1L
        val dupe = intArrayOf(1, 3, 8, 20)
        val out = JSONArray(); var gems = 0; var rare = false
        for (k in 1..n) {
            val r = rnd.nextInt(100)
            var i = when { r < 55 -> 0; r < 83 -> 1; r < 96 -> 2; else -> 3 }
            if (n == 10 && k == 10 && !rare && i == 0) i = 1   // 10'luda en az bir Nadir
            if (i > 0) rare = true
            if (have[i] >= 226) gems += dupe[i] else have[i]++
            out.put(i)
        }
        return JSONObject().put("results", out).put("gems", gems).put("cost", cost)
    }

    // ------------------------------------------------------------------ araç siparişi (Tamirci Viktor)
    private fun vehicleOrder(kind: Int, now: Long): JSONObject {
        deliver(now)
        val (item, title, min) = when (kind) { 0 -> Triple("veh_moto", "Motosiklet", 10); 1 -> Triple("veh_car", "Araba", 30); else -> throw Refuse("Araç yok") }
        if (arr("orders").length() >= 2) throw Refuse("Viktor şu an 2 araç üretiyor, biri bitince gel")
        val at = now + min * MIN
        arr("orders").put(JSONObject().put("name", title).put("item", item).put("ready", at)); persist()
        return JSONObject().put("ok", true).put("ready", at)
    }

    private fun deliver(now: Long) {
        val ready = arr("orders").objs().filter { it.optLong("ready") <= now }
        if (ready.isEmpty()) return
        drop("orders") { it.optLong("ready") <= now }
        for (o in ready) mail(now, "Tamirci Viktor", "${o.optString("name")} Hazır!",
            "Aracın hazır. Anahtarı çantana al, kullanınca aracın yanına gelir. Bozulursa bana getir, onarırım.", "reward", items = listOf(o.optString("item") to 1))
        persist()
    }

    // ------------------------------------------------------------------ devlet üsleri
    private const val CYCLE = 15 * MIN
    /** bir üs bu kadar ödülden sonra devlete döner: savaş alanı hiç boşalmaz */
    private const val HOLD = 4
    private val REWARDS = listOf("titan_shard" to 1, "potion_heal" to 2, "potion_heal" to 2, "potion_speed" to 2, "potion_power" to 2,
        "medkit" to 3, "medkit" to 3, "dark_crystal" to 1, "electronics" to 5, "battery" to 4)

    private fun shift(id: Int) = id * 37_000L % CYCLE
    private fun cycle(id: Int, now: Long) = Math.floorDiv(now + shift(id), CYCLE)
    private fun cycleEnd(id: Int, c: Long) = (c + 1) * CYCLE - shift(id)
    /** ödül üs ve zaman diliminden hesaplanır: haritada görünen neyse postaya da o gelir */
    private fun reward(id: Int, c: Long) = REWARDS[Random(c * 131 + id).nextInt(REWARDS.size * 7) % REWARDS.size]

    private fun basesTick(now: Long) {
        val own = arr("bases").objs()
        if (own.isEmpty()) return
        var changed = false
        for (b in own) {
            val id = b.optInt("id"); var paid = b.optInt("paid"); var c = b.optLong("cycle")
            // saat geri alındıysa bekleme uzamasın
            if (c > cycle(id, now)) { c = cycle(id, now); b.put("cycle", c); changed = true }
            val got = LinkedHashMap<String, Int>()
            while (paid < HOLD && cycleEnd(id, c) <= now) { reward(id, c).let { (k, n) -> got.merge(k, n, Int::plus) }; c++; paid++ }
            if (got.isEmpty()) continue
            changed = true
            b.put("paid", paid).put("cycle", c)
            val lost = paid >= HOLD
            mail(now, "Cephe Karargâhı", "Devlet Üssü ${id + 1}: Ganimet",
                if (lost) "Tuttuğun üsten son sevkiyat geldi. Devlet askerleri üssü geri aldı; yeniden baskın yapabilirsin."
                else "Tuttuğun üsten yeni sevkiyat geldi. Üs hâlâ senin.", "reward", items = got.toList())
        }
        if (changed) { drop("bases") { it.optInt("paid") >= HOLD }; persist() }
    }

    private fun bases(now: Long): JSONObject {
        val own = arr("bases").objs().associateBy { it.optInt("id") }
        return JSONObject().put("now", now).put("bases", JSONArray((0 until 50).map { id ->
            val c = cycle(id, now); val (item, n) = reward(id, c); val b = own[id]
            JSONObject().put("id", id).put("owner", if (b != null) ID else 0L).put("name", if (b != null) st.optString("name") else "")
                .put("color", if (b != null) 0x40A0E0 else 0).put("reward", item).put("n", n).put("end", cycleEnd(id, c)).put("cap", b?.optLong("at") ?: 0L)
        }))
    }

    private fun capture(id: Int, now: Long) {
        if (id !in 0..49) throw Refuse("Geçersiz üs")
        if (level < 10) throw Refuse("Üs baskını için en az 10. seviye olmalısın")
        basesTick(now)
        if (arr("bases").objs().any { it.optInt("id") == id }) throw Refuse("Bu üs zaten senin")
        arr("bases").put(JSONObject().put("id", id).put("at", now).put("cycle", cycle(id, now)).put("paid", 0)); persist()
    }
}

/**
 * Çevrimdışı sürümün metinleri: başka oyuncu, klan, sohbet ya da mağaza isteyen cümlelerin tek oyunculu karşılıkları.
 * Metinler Rust çekirdeğinden, ekranlardan ve [LocalServer]'dan gelir; hepsi [I18n.t]'den geçtiği için değişim tek yerde
 * yapılır ve çağrı yerlerine dokunulmaz. Çevrimiçi sürümde hiçbir şey değişmez.
 */
object OfflineText {
    private val MAP = mapOf(
        // öğretici ve görevler
        "Ödüller, destek yanıtları ve klan davetleri postana gelir. Sağ üstteki zarf tuşuna dokun." to
            "Ödüller, duyurular ve sipariş ettiğin araçlar postana gelir. Sağ üstteki zarf tuşuna dokun.",
        "5. seviyede sohbet açılır; diğer hayatta kalanlarla konuşabilirsin." to "Her seviyede canın ve yumruğun güçlenir, elmas da kazanırsın.",
        "Öğretici bitti. Sohbet açıldı; yalnız değilsin. Yolun açık olsun!" to "Öğretici bitti. Artık kendi ayaklarının üstündesin. Yolun açık olsun!",
        "Şehri tanıdın. Titan büyük ganimet bırakır ama klansız gidene mezar olur." to "Şehri tanıdın. Titan büyük ganimet bırakır ama hazırlıksız gidene mezar olur.",
        "Asıl savaş Cephe Hattı'nda: devlet üsleri ve klanların kapıştığı yer. Oraya Büyücü Aldric götürür." to
            "Asıl savaş Cephe Hattı'nda: elli devlet üssü orada. Oraya Büyücü Aldric götürür.",
        "Hava saldırısını sağ atlattın! Gerçek üslerde de olur: tuttuğun üssü klanınla savunmalısın. Artık hazırsın asker." to
            "Hava saldırısını sağ atlattın! Gerçek üslerde de olur: tuttuğun üssü devlet er geç geri almaya gelir. Artık hazırsın asker.",
        "Doğuda, devlet üslerinin ve klanların kapıştığı yer: Cephe Hattı." to "Doğuda, devlet üslerinin sıralandığı savaş alanı: Cephe Hattı.",
        "Cephe sıcak demek. Klanınla gitmeden üs almaya kalkma." to "Cephe sıcak demek. Ağır zırhın ve iksirin olmadan üs almaya kalkma.",
        "Tek başına gidilmez. Klanınla git, ağır silah ve bol iksir al. Titan'ı yenersen senin adın destan olur." to
            "Hazırlıksız gidilmez. Köpeğini, ağır silahını ve bol iksir al. Titan'ı yenersen senin adın destan olur.",
        // NPC konuşmaları
        "Üsleri klanınla ele geçirirsin; tuttuğun üs klanına tecrübe ve ödül kazandırır." to "Ele geçirdiğin üs sana düzenli sevkiyat yollar; ganimet postana gelir.",
        "Motosiklet tek kişilik ama çeviktir. Araba iki kişiliktir; yanına bir arkadaşını al." to "Motosiklet çeviktir, araba dayanıklı. Hangisini süreceğin yola bağlı.",
        "Askerleri temizleyip klanınla bayrağın dibinde on saniye durursan üs klanının olur." to "Askerleri temizleyip bayrağın dibinde on saniye durursan üs senin olur.",
        "Üs almak için önce askerleri temizle, sonra bayrak halkasında on saniye dur. Klanın yoksa üs tutamazsın." to
            "Üs almak için önce askerleri temizle, sonra bayrak halkasında on saniye dur. Dördüncü sevkiyattan sonra devlet üssü geri alır.",
        "Cephe Hattı'nda klanların gece boyu çatıştığı söyleniyor." to "Cephe Hattı'ndan gece boyu silah sesleri geldiği söyleniyor.",
        // eşya ve bölge açıklamaları
        "Yetenek ağacında ve Elmas Sandığı'nda harcanır; Mağaza'dan alınır." to "Yetenek ağacında harcanır. Seviye atlayınca, sezon biletinden ve etkinliklerden kazanılır.",
        "Devlet ve klan üslerinin kapıştığı savaş alanı. Zombi yok: üsleri askerler (botlar) korur. Klanınla üs ele geçir." to
            "Devlet üslerinin sıralandığı savaş alanı. Zombi yok: üsleri askerler korur. Üs ele geçir, sevkiyatını al.",
        // harita ve üs kartı
        "Klanının Üssü" to "Senin Üssün",
        "Devlet Üssü Ödül Vermez; Klanla Ele Geçir" to "Ele Geçir: Sevkiyatı Postana Gelsin",
        "Klana Dakikada 15 Tecrübe" to "Sevkiyatlar Postana Gelir",
        // etkinlik ve unvan
        "Kanlı Ay Etkinliğinde İlk 10" to "Kan Ayı Etkinliğinin İkinci Hedefi",
        "Sıralamada İlk 10'a Ya Da Bir Etkinlikte İlk 3'e Girince Unvan Kazanırsın. Etkinlik Unvanları 30 Gün Geçerlidir." to
            "Bir Etkinliğin Son Üç Hedefine Ulaşınca Unvan Kazanırsın. Etkinlik Unvanları 30 Gün Geçerlidir.",
        // bilgi penceresi
        "Bir klana katıl ya da kendi klanını kur. Klanınla devlet üslerine baskın yap, üssü ele geçir ve klan deponu doldur." to
            "Cephe Hattı'ndaki elli devlet üssüne baskın yap. Askerleri temizle, bayrağı al; ganimet postana gelsin.",
        "Haritada askerlerin koruduğu devlet üsleri var. Keşfettiğinde üssün vereceği ödülü ve kalan süreyi haritada görürsün. Klan olarak ele geçir, süre bitene kadar savun." to
            "Haritada askerlerin koruduğu devlet üsleri var. Keşfettiğinde üssün vereceği ödülü ve kalan süreyi haritada görürsün. Ele geçirince dört sevkiyat boyunca senin kalır.",
        "Ödül postaları, etkinlik duyuruları, arkadaşlık istekleri ve klan davetleri geldiğinde sana haber verelim mi?" to
            "Aracın hazır olunca, üssünden sevkiyat gelince ve yeni etkinlik başlayınca sana haber verelim mi?",
    )

    private val TRIGGER = Regex("""[Kk]lan|[Ss]ohbet|Mağaza|[Ss]ıra|sıcak demek|iki kişiliktir|klansız|[İi]lk 10|Tek başına|Takas|takas""")
    private val cache = object : LinkedHashMap<String, String>(128, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?) = size > 600
    }

    fun swap(s: String): String {
        if (Mode.online || s.length < 6 || !TRIGGER.containsMatchIn(s)) return s
        synchronized(cache) { cache[s]?.let { return it } }
        val r = find(s)
        synchronized(cache) { cache[s] = r }
        return r
    }

    /** Birebir; olmazsa satır satır, "A · B" parçaları ve "Metin (ödüller)" biçimi */
    private fun find(s: String): String {
        MAP[s]?.let { return it }
        for (sep in listOf("\n", " · ")) if (s.contains(sep)) return s.split(sep).joinToString(sep) { find(it) }
        val o = s.lastIndexOf(" (")
        if (o > 0 && s.endsWith(")")) MAP[s.substring(0, o)]?.let { return it + s.substring(o) }
        return s
    }
}
