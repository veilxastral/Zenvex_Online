package com.zenvex.online.ui

import android.app.Activity
import android.graphics.Bitmap
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.PixelCopy
import java.io.File
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Otomatik gösterim (yalnız test): oyunu açıp ekranları sırayla gezer ve her birinin görüntüsünü kaydeder.
 * Başlatma: adb shell am start -n com.zenvex.online/.MainActivity --es screen Loading --ez demo true
 * Görüntüler: /sdcard/Android/data/com.zenvex.online/files/demo altında PNG (CI bunları çekip yükler).
 */
object Demo {
    @Volatile var on = false
    private val thread by lazy { HandlerThread("demo-shot").also { it.start() } }

    private var account = -1L

    /**
     * Gösterim canlı sunucuya hiç bağlanmaz: ekranlar tools/demo/canned.sql'in ürettiği hazır yanıtlarla dolar (uydurma oyuncular).
     * Görüntüler herkese açık depoya konduğu için gerçek oyuncuların adı ve sohbeti görünmemeli. Dosya yalnız hata ayıklama paketinde.
     */
    fun prepare(ctx: android.content.Context) {
        val fn = HashMap<String, String>()
        runCatching {
            val raw = ctx.assets.open("demo/canned.json").bufferedReader().use { it.readText() }
            val shift = System.currentTimeMillis() - org.json.JSONObject(raw).getLong("at")
            // zaman damgaları (13 haneli) bugüne taşınır: sezon ve etkinlik sayaçları hep açık görünür
            val o = org.json.JSONObject(Regex("(?<![0-9])1[789][0-9]{11}(?![0-9])").replace(raw) { (it.value.toLong() + shift).toString() })
            account = o.getLong("id")
            val f = o.getJSONObject("fn")
            for (k in f.keys()) fn[k] = f.get(k).toString()
        }.onFailure { Log.w("ZXDEMO", it.toString()) }
        com.zenvex.online.net.Supa.preview = fn
    }

    fun login() {
        if (account < 0) return
        com.zenvex.online.game.Account.previewLogin(account)
        com.zenvex.online.game.Account.refresh()
        com.zenvex.online.game.Pass.sync()
    }

    fun dir(act: Activity) = File(act.getExternalFilesDir(null), "demo").also { it.mkdirs() }

    /** Pencerenin tamamını (SurfaceView dahil) PNG olarak kaydeder. */
    suspend fun shot(act: Activity, name: String) {
        // CI betiği bu satırı görünce adb screencap alır; ekran bu sırada sabit tutulur
        Log.i("ZXDEMO", "ready $name")
        kotlinx.coroutines.delay(4000)
        val v = act.window.decorView
        if (v.width == 0) return
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        val ok = suspendCancellableCoroutine { c ->
            PixelCopy.request(act.window, bmp, { r -> c.resume(r == PixelCopy.SUCCESS) }, Handler(thread.looper))
        }
        if (!ok) { Log.w("ZXDEMO", "shot failed $name"); return }
        File(dir(act), "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        Log.i("ZXDEMO", "shot $name")
    }

    fun done(act: Activity) {
        File(dir(act), "done").writeText("ok")
        Log.i("ZXDEMO", "done")
    }
}
