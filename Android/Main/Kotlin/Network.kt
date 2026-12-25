package com.zenvex.online.net

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import com.zenvex.online.BuildConfig
import com.zenvex.online.game.LocalServer
import com.zenvex.online.game.Mode
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject

/**
 * Oyunun kendi sunucusuna ince istemci. [rpc]: hesap, kayıt, posta, klan gibi `zx_*` işlevleri (`<adres>/rpc/<işlev>`);
 * [fn]: resim gibi ayrı uçlar (`<adres>/functions/<ad>`). Adres Backend.properties içindedir; boşsa oyun internetsizdir
 * ve istekleri telefondaki [LocalServer] yanıtlar. Canlı oyun bağlantısı [GameNet].
 */
object Backend {
    /** ilk ağ isteğinde kurulur (ekran görüntüsü testlerinde ağ hiç kullanılmaz; OkHttp 5 Android TLS katmanını kurarken arar) */
    val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .pingInterval(20, TimeUnit.SECONDS)
            .build()
    }
    private val io = Executors.newFixedThreadPool(3)
    private val main = Handler(Looper.getMainLooper())
    private val json = "application/json".toMediaType()

    val configured: Boolean get() = BuildConfig.SERVER_URL.isNotEmpty()

    class RpcError(msg: String) : Exception(msg)

    /** Eşzamanlı çağrı (arka plan iş parçacığında kullan). Dönen gövde ham JSON metnidir. */
    fun rpcSync(fn: String, args: JSONObject = JSONObject()): String {
        // çevrimdışı sürüm: ağa çıkılmaz, sunucunun yerine telefondaki karşılığı yanıtlar
        if (!Mode.online) return try { LocalServer.call(fn, args) } catch (e: LocalServer.Refuse) { throw RpcError(e.message.orEmpty()) }
        if (!configured) throw RpcError("Sunucu ayarlanmadı")
        if (!com.zenvex.online.game.Integrity.ok) throw RpcError(com.zenvex.online.game.Integrity.reason)
        val req = Request.Builder()
            .url("${BuildConfig.SERVER_URL}/rpc/$fn")
            .post(args.toString().toRequestBody(json))
            .build()
        val body: String
        val code: Int
        try {
            http.newCall(req).execute().use { r: Response -> code = r.code; body = r.body.string() }
        } catch (e: Exception) {
            throw RpcError("Sunucuya ulaşılamadı")
        }
        if (code !in 200..299) {
            val m = runCatching { JSONObject(body).optString("message") }.getOrNull()
            Log.w("zenvex", "rpc $fn $code $body")
            // oyun sırasında yasaklanan / silinen hesap: hangi çağrıda olursa olsun hemen yasak ekranına düşer
            if (m != null && (m.contains("BAN|") || m.contains("Bu hesap silindi"))) main.post { com.zenvex.online.game.Account.checkBan(m) }
            throw RpcError(
                when {
                    code == 404 -> "Sunucu kurulumu eksik (veritabanı)"
                    !m.isNullOrBlank() -> m
                    else -> "Sunucu hatası ($code)"
                },
            )
        }
        return body
    }

    /** Ayrı sunucu ucu (ör. destek resmi). Hata gövdesindeki "error" mesajı istisnaya taşınır. */
    fun fnSync(name: String, args: JSONObject): String {
        if (!Mode.online) throw RpcError("Sunucuya ulaşılamadı")
        if (!configured) throw RpcError("Sunucu ayarlanmadı")
        val req = Request.Builder()
            .url("${BuildConfig.SERVER_URL}/functions/$name")
            .post(args.toString().toRequestBody(json))
            .build()
        val body: String
        val code: Int
        try {
            http.newCall(req).execute().use { r: Response -> code = r.code; body = r.body.string() }
        } catch (e: Exception) {
            throw RpcError("Sunucuya ulaşılamadı")
        }
        if (code !in 200..299) {
            val m = runCatching { JSONObject(body).optString("error") }.getOrNull()
            Log.w("zenvex", "fn $name $code $body")
            throw RpcError(if (!m.isNullOrBlank()) m else "Sunucu hatası ($code)")
        }
        return body
    }

    fun fn(name: String, args: JSONObject, done: (Result<String>) -> Unit) {
        io.execute {
            val r = runCatching { fnSync(name, args) }
            main.post { done(r) }
        }
    }

    /** Arka planda çağırır, sonucu ana iş parçacığında verir. */
    fun rpc(fn: String, args: JSONObject = JSONObject(), done: (Result<String>) -> Unit) {
        io.execute {
            val r = runCatching { rpcSync(fn, args) }
            main.post { done(r) }
        }
    }

    fun bg(block: () -> Unit) = io.execute { runCatching(block).onFailure { Log.w("zenvex", "bg", it) } }
}

/**
 * Kendi oyun sunucumuza (Rust/Server) tek WebSocket bağlantısı. Bölge değişince [area] çağrılır (oda değişir), konumlar sunucudan "P" paketiyle toplu gelir, ev sahibini sunucu seçer ([onHost]).
 *
 * [hello]: her bağlanışta kimlik mesajı (oturum numarası + oturum sırrıyla imza); null ise bağlanılmaz.
 */
class GameNet(
    private val url: String,
    private val hello: () -> JSONObject?,
    private val onBroadcast: (event: String, payload: JSONObject) -> Unit,
    private val onPresence: (joins: JSONObject, leaves: JSONObject, full: Boolean) -> Unit,
    private val onStatus: (String) -> Unit,
    private val onHost: (String) -> Unit,
) {
    private var ws: WebSocket? = null
    @Volatile var joined = false
        private set
    @Volatile var pingMs = -1
        private set
    @Volatile private var closed = false
    private var meta: JSONObject? = null
    @Volatile private var areaIdx = -1
    private var backoff = 1000L
    private val timer = Executors.newSingleThreadScheduledExecutor()
    private var beat: ScheduledFuture<*>? = null
    @Volatile private var pingId = 0L
    @Volatile private var pingAt = 0L

    fun open() {
        closed = false
        connect()
    }

    private fun connect() {
        if (closed) return
        val h = hello() ?: run { onStatus("Oturum yok"); return }
        onStatus("Bağlanıyor…")
        ws = Backend.http.newWebSocket(Request.Builder().url(url).build(), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send(h.toString())
            }

            override fun onMessage(webSocket: WebSocket, text: String) = handle(webSocket, text)

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                Log.w("zenvex", "oyun sunucusu: ${t.message}")
                drop()
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = drop()
        })
    }

    private fun handle(socket: WebSocket, text: String) {
        val m = runCatching { JSONObject(text) }.getOrNull() ?: return
        when (val t = m.optString("t")) {
            "welcome" -> {
                joined = true
                backoff = 1000L
                onStatus("Çevrimiçi")
                meta?.let { socket.send(JSONObject().put("t", "track").put("meta", it).toString()) }
                if (areaIdx >= 0) socket.send(JSONObject().put("t", "area").put("a", areaIdx).toString())
                beat?.cancel(false)
                beat = timer.scheduleWithFixedDelay({
                    pingId++; pingAt = SystemClock.elapsedRealtime()
                    ws?.send(JSONObject().put("t", "ping").put("i", pingId).toString())
                }, 1, 3, TimeUnit.SECONDS)
            }
            "pong" -> if (m.optLong("i") == pingId) pingMs = (SystemClock.elapsedRealtime() - pingAt).toInt()
            "err" -> { onStatus(m.optString("msg").take(60)); closed = true; socket.close(1000, null) }
            "pres" -> onPresence(m.optJSONObject("joins") ?: JSONObject(), m.optJSONObject("leaves") ?: JSONObject(), m.optBoolean("full"))
            "host" -> onHost(m.optString("h"))
            // konum paketi: [[uid, s0, s1, ...], ...] → her biri bir "p" olayı
            "P" -> {
                val l = m.optJSONArray("l") ?: return
                for (i in 0 until l.length()) {
                    val e = l.optJSONArray(i) ?: continue
                    val s = org.json.JSONArray()
                    for (k in 1 until e.length()) s.put(e.optDouble(k))
                    onBroadcast("p", JSONObject().put("u", e.optString(0)).put("s", s))
                }
            }
            else -> onBroadcast(t, m)
        }
    }

    private fun drop() {
        joined = false
        pingMs = -1
        beat?.cancel(false)
        if (closed) return
        onStatus("Bağlantı koptu, yeniden deneniyor…")
        val wait = backoff
        backoff = (backoff * 2).coerceAtMost(15000L)
        timer.schedule({ connect() }, wait, TimeUnit.MILLISECONDS)
    }

    /** Bölge değişti: sunucu oyuncuyu o bölgenin odasına alır */
    fun area(a: Int) {
        areaIdx = a
        if (joined) ws?.send(JSONObject().put("t", "area").put("a", a).toString())
    }

    fun send(event: String, payload: JSONObject) {
        if (!joined) return
        val o = JSONObject(payload.toString()).put("t", event)
        ws?.send(o.toString())
    }

    fun track(meta: JSONObject) {
        this.meta = meta
        if (joined) ws?.send(JSONObject().put("t", "track").put("meta", meta).toString())
    }

    fun close() {
        closed = true
        joined = false
        beat?.cancel(false)
        ws?.close(1000, null)
        ws = null
        timer.shutdown()
    }

    fun reconnectNow() {
        if (closed || joined) return
        backoff = 200L
        ws?.cancel()
    }
}
