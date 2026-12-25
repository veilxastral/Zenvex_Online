package com.zenvex.online.game

import android.app.Activity
import android.os.Debug
import android.os.SystemClock
import android.util.Log
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * Deneme oyuncusu (yalnız hata ayıklama sürümü): uygulamayı oyuncu gibi oynar. Düğmelere gerçek dokunuşla basar, dünyada
 * Rust/Core/Test_Player.rs yürür ve dövüşür, ekranları denetler (sığmayan yazı, çevrilmemiş metin, ekran dışı düğme),
 * kare sürelerini ve belleği ölçer. Yerel deneme arka ucuna bağlanır (Tools/Local_Backend.py), canlı sunucuya değil.
 *
 * Çevrimdışı sürümde sunucu yoktur: "yalniz" ilk açılıştan başlar, "devam" uygulama öldürüldükten sonra kaydı sınar.
 *
 * adb shell am start -n com.zenvex.online/.MainActivity --es deneme tek|a|b|yalniz|devam --es lang tr
 */
object Deneme {
    @Volatile var on = false
        private set
    private const val TAG = "ZXDENEME"
    private var rol = ""
    @Volatile private var tohum = 1L
    /** bot girdiyi versin mi (arayüz denenirken durur) */
    @Volatile private var bot = false
    private lateinit var act: Activity
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private external fun botKare(h: Long, tohum: Long, dt: Float, out: FloatArray): Int
    private external fun botOzet(): String

    fun basla(act: Activity) {
        val r = act.intent?.getStringExtra("deneme") ?: return
        if (Mode.online && !com.zenvex.online.BuildConfig.SB_URL.startsWith("http://10.0.2.2")) { Log.w(TAG, "yalnız yerel arka uçla çalışır"); return }
        this.act = act
        rol = r; on = true
        tohum = act.intent.getStringExtra("tohum")?.toLongOrNull() ?: 1L
        // ayara da yazılır: yalnız I18n yüklenirse ilk ayar kaydında cihaz diline dönülüyordu
        act.intent.getStringExtra("lang")?.let { Settings.markLanguageChosen(act); Settings.save(act, Settings.current.copy(language = it)) }
        // iki emülatör aynı makinede: en düşük görüntü ayarı (yazılımsal ekran kartı 3 kare/sn veriyordu)
        if (rol == "a" || rol == "b") Settings.save(act, Settings.current.withPreset(0))
        not("başladı rol=$rol dil=${I18n.lang}")
        scope.launch {
            try { senaryo() } catch (e: Exception) { Log.e(TAG, "SORUN senaryo durdu: $e", e) }
            olcumYaz("son")
            not("iş parçacıkları: " + Thread.getAllStackTraces().keys.groupingBy { it.name.replace(Regex("\\d+"), "#") }.eachCount().toSortedMap())
            not("bitti")
        }
    }

    private fun not(s: String) { Log.i(TAG, s) }
    private fun sorun(s: String) { Log.w(TAG, "SORUN $s") }

    // ================================================================= oyun döngüsü
    @Volatile private var botUs = 0
    /** iki oyunculu denemede: en yakın oyuncuya nişan alıp ateş eder */
    @Volatile private var nisan = false
    fun girdi(h: Long, dt: Float, out: FloatArray) {
        if (nisan) {
            val o = Online.nearest(3000f); val hd = GameSession.hud()
            if (o != null) {
                val dx = o.x - hd[Native.PX]; val dy = o.y - hd[Native.PY]; val d = kotlin.math.hypot(dx, dy).coerceAtLeast(1f)
                out[0] = if (d > 500f) dx / d else 0f; out[1] = if (d > 500f) dy / d else 0f
                out[2] = dx / d; out[3] = dy / d; out[4] = 1f
            }
            return
        }
        if (!bot) return
        val us = botKare(h, tohum, dt, out)
        botUs = us
    }

    private val gN = LongArray(60_000); private val cN = LongArray(60_000)
    /** oyun iş parçacığının kare başına gerçek işlemci süresi (emülatörün yavaş ekran kartını beklemek sayılmaz) */
    private val iN = LongArray(60_000); private var sonIslemci = 0L
    @Volatile private var nK = 0
    private var ilk = 0L
    /** GameView her kareden sonra: güncelleme ve çizim süresi (ns); botun düşünmesi güncellemeden düşülür */
    fun kare(guncelle: Long, ciz: Long) {
        if (!on) return
        if (nK == 0) ilk = SystemClock.elapsedRealtime()
        val isl = Debug.threadCpuTimeNanos(); val fark = isl - sonIslemci - botUs * 1000L; sonIslemci = isl
        if (nK < gN.size) { iN[nK] = fark.coerceIn(0L, 1_000_000_000L); gN[nK] = guncelle - botUs * 1000L; cN[nK] = ciz; nK++ }
        botUs = 0
    }

    private fun yuzde(a: LongArray, n: Int, p: Double): String {
        if (n == 0) return "-"
        val s = a.copyOf(n); s.sort()
        return "%.1f".format(java.util.Locale.ROOT, s[((n - 1) * p).toInt()] / 1e6)
    }

    private fun olcumYaz(ad: String) {
        val n = nK; if (n == 0) return
        val sn = (SystemClock.elapsedRealtime() - ilk) / 1000.0
        val mi = Debug.MemoryInfo(); Debug.getMemoryInfo(mi)
        val rt = Runtime.getRuntime()
        not("OLCUM $ad kare/sn=%.1f guncelle p50=%s p95=%s p99=%s enCok=%s ciz p50=%s p95=%s p99=%s enCok=%s islemci p50=%s p95=%s p99=%s (ms) java=%dMB yerel=%dMB pss=%dMB grafik=%sKB is_parcacigi=%d".format(
            java.util.Locale.ROOT, n / sn, yuzde(gN, n, .5), yuzde(gN, n, .95), yuzde(gN, n, .99), yuzde(gN, n, 1.0),
            yuzde(cN, n, .5), yuzde(cN, n, .95), yuzde(cN, n, .99), yuzde(cN, n, 1.0), yuzde(iN, n, .5), yuzde(iN, n, .95), yuzde(iN, n, .99),
            (rt.totalMemory() - rt.freeMemory()) shr 20, Debug.getNativeHeapAllocatedSize() shr 20, mi.totalPss shr 10,
            mi.getMemoryStat("summary.graphics"), Thread.activeCount()))
        nK = 0
    }

    // ================================================================= ekranı okuma ve dokunma
    private fun kokler(): List<RootForTest> {
        val out = ArrayList<RootForTest>()
        fun gez(v: View) {
            if (v is RootForTest) out += v
            if (v is ViewGroup) for (i in 0 until v.childCount) gez(v.getChildAt(i))
        }
        gez(act.window.decorView)
        return out
    }

    private fun dugumler(): List<SemanticsNode> = kokler().flatMap { runCatching { it.semanticsOwner.getAllSemanticsNodes(mergingEnabled = false) }.getOrDefault(emptyList()) }

    private fun SemanticsNode.yazi(): String =
        config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text } ?: config.getOrNull(SemanticsProperties.EditableText)?.text ?: ""
    private fun SemanticsNode.etiket(): String = config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ").orEmpty()
    private fun duz(s: String) = s.lowercase(java.util.Locale.ROOT).replace("i̇", "i").replace('ı', 'i').trim()
    private fun Rect.icinde() = right > 0 && bottom > 0 && left < act.window.decorView.width && top < act.window.decorView.height && width > 1 && height > 1

    /** [ad] Türkçe anahtar: etkin dildeki karşılığı da aranır. Tam eşleşme önce, sonra içeren. En üstte çizilen (sonuncu) seçilir. */
    private fun bul(ad: String, tam: Boolean = false): SemanticsNode? {
        val ar = setOf(duz(ad), duz(I18n.show(ad, true)), duz(I18n.t(ad)))
        val l = dugumler().filter { it.boundsInWindow.icinde() }
        return l.lastOrNull { duz(it.yazi()) in ar || duz(it.etiket()) in ar }
            ?: if (tam) null else l.lastOrNull { n -> ar.any { a -> a.length > 3 && duz(n.yazi()).contains(a) } }
    }

    private fun parmak(x: Float, y: Float, ms: Long = 60, x2: Float = x, y2: Float = y) {
        val t = SystemClock.uptimeMillis()
        fun gonder(a: Int, at: Long, px: Float, py: Float) {
            val e = MotionEvent.obtain(t, at, a, px, py, 0); e.source = android.view.InputDevice.SOURCE_TOUCHSCREEN
            act.dispatchTouchEvent(e); e.recycle()
        }
        gonder(MotionEvent.ACTION_DOWN, t, x, y)
        if (x2 != x || y2 != y) for (i in 1..8) gonder(MotionEvent.ACTION_MOVE, t + ms * i / 9, x + (x2 - x) * i / 8, y + (y2 - y) * i / 8)
        gonder(MotionEvent.ACTION_UP, t + ms, x2, y2)
    }

    private suspend fun dokun(ad: String, sn: Double = 8.0, tam: Boolean = false, zorunlu: Boolean = true): Boolean {
        val son = SystemClock.elapsedRealtime() + (sn * 1000).toLong()
        while (true) {
            bul(ad, tam)?.let { n ->
                val b = n.boundsInWindow
                parmak(b.center.x, b.center.y); not("dokun: $ad"); delay(700); return true
            }
            if (SystemClock.elapsedRealtime() > son) break
            delay(200)
        }
        if (zorunlu) sorun("düğme bulunamadı: $ad · ekranda: ${gorunen().take(300)}")
        return false
    }

    private suspend fun bekle(ad: String, sn: Double): Boolean {
        val son = SystemClock.elapsedRealtime() + (sn * 1000).toLong()
        while (SystemClock.elapsedRealtime() < son) { if (bul(ad) != null) return true; delay(200) }
        return false
    }
    private fun gorunen() = dugumler().filter { it.boundsInWindow.icinde() }.map { it.yazi() }.filter { it.isNotBlank() }.joinToString(" | ")

    private suspend fun yaz(sira: Int, metin: String) {
        val f = dugumler().filter { it.config.getOrNull(SemanticsActions.SetText) != null }.getOrNull(sira) ?: run { sorun("yazı alanı yok ($sira)"); return }
        val b = f.boundsInWindow
        parmak(b.center.x, b.center.y); delay(500)
        if (f.config.getOrNull(SemanticsActions.SetText)?.action?.invoke(AnnotatedString(metin)) != true) sorun("yazı alanı kabul etmedi ($sira)"); delay(400)
    }

    private suspend fun geri() { (act as ComponentActivity).onBackPressedDispatcher.onBackPressed(); delay(600) }

    /** CI betiği "ready" satırını görünce ekranı yakalar */
    private suspend fun cek(ad: String) { denetle(ad); Log.i("ZXDEMO", "ready ${rol}_$ad"); delay(1500) }

    private val gorulen = HashSet<String>()
    private val TR = Regex("[ğışĞİŞ]")
    /** çevrimdışı sürümde görünmemesi gerekenler */
    private val IZ = Regex("\\b[Kk]lan|[Ss]ohbet|Mağaza|[Tt]akas|Sıralama|Arkadaş|Sunucu|Hesap Aç|Giriş Yap|Bağlantı|Çevrimiçi Oyuncu")
    /** Ekrandaki yazılar: sığmayıp kesilen, ekrandan taşan, çevrilmemiş kalan; küçük dokunma alanı */
    private fun denetle(ekran: String) {
        val w = act.window.decorView.width; val h = act.window.decorView.height
        val dp = act.resources.displayMetrics.density
        for (n in dugumler()) {
            val b = n.boundsInWindow; if (!b.icinde()) continue
            val s = n.yazi()
            if (s.isNotBlank()) {
                val l = ArrayList<TextLayoutResult>()
                val r = if (n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(l) == true) l.firstOrNull() else null
                if (r != null && r.lineCount > 0 && r.isLineEllipsized(r.lineCount - 1) && gorulen.add("k$ekran$s")) sorun("KESIK [$ekran] \"$s\"")
                if (!Mode.online && I18n.lang == "tr" && IZ.containsMatchIn(s) && gorulen.add("i$s")) sorun("CEVRIMICI IZ [$ekran] \"$s\"")
                if (I18n.lang !in setOf("tr", "az") && TR.containsMatchIn(s) && gorulen.add("c$s")) sorun("CEVIRISIZ [$ekran] \"$s\"")
                if ((b.left < -2 || b.right > w + 2 || b.top < -2 || b.bottom > h + 2) && n.boundsInRoot.width > 4 && gorulen.add("t$ekran$s")) sorun("TASAN [$ekran] \"$s\" $b")
            }
            if (n.config.getOrNull(SemanticsActions.OnClick) != null) {
                val sz = n.size
                if ((sz.width / dp < 28 || sz.height / dp < 28) && gorulen.add("d$ekran${n.id}")) not("KUCUK [$ekran] ${(sz.width / dp).toInt()}x${(sz.height / dp).toInt()} dp \"${s.ifEmpty { n.etiket() }}\" $b")
            }
        }
    }

    // ================================================================= senaryolar
    /** Oyun ekranı önde mi (üstünde pencere yok). Çevrimdışında sohbet yoktur: menü ve çanta tuşları birlikte yalnız orada görünür */
    private fun hudda() = if (Mode.online) bul("Genel Sohbet") != null else bul("Menü", tam = true) != null && bul("Çanta", tam = true) != null
    private val oyunda get() = Session.state.value == Session.State.Live
    private fun prof() = GameSession.ui("profile")

    private suspend fun senaryo() {
        giris(when (rol) { "a" -> "DenemeAyse"; "b" -> "DenemeBora"; else -> "Deneme${(100..999).random()}" })
        when (rol) {
            "a", "b" -> ikili()
            "yalniz" -> { tek(); GameSession.save(); isaretle() }
            "devam" -> devam()
            else -> tek()
        }
    }

    private val isaret get() = act.getSharedPreferences("deneme", 0)
    /** Uygulama birazdan öldürülecek: açılınca aynı yerden sürmeli */
    private fun isaretle() { val p = prof(); isaret.edit().putInt("sv", p.optInt("level")).putLong("altin", p.optLong("gold")).putString("ad", Account.name.value).commit(); not("işaret sv=${p.optInt("level")} altin=${p.optLong("gold")}") }

    /** Çevrimdışı: uygulama öldürülüp açıldı; ad sorulmamalı, ilerleme yerinde olmalı */
    private suspend fun devam() {
        val p = prof(); val m = isaret
        if (Account.name.value != m.getString("ad", "")) sorun("ad değişti: ${m.getString("ad", "")} → ${Account.name.value}")
        if (p.optInt("level") < m.getInt("sv", 0)) sorun("seviye geri gitti: ${m.getInt("sv", 0)} → ${p.optInt("level")}")
        if (p.optInt("level") == m.getInt("sv", 0) && p.optLong("gold") < m.getLong("altin", 0)) sorun("altın eksildi: ${m.getLong("altin", 0)} → ${p.optLong("gold")}")
        not("devam: sv=${p.optInt("level")} altin=${p.optLong("gold")}")
        bot = true; delay(20_000); bot = false; cek("devam")
    }

    /** Uygulamanın ilk açılışı → bilgilendirme → hesap → lobi → oyun */
    private suspend fun giris(ad: String) {
        val t0 = SystemClock.elapsedRealtime()
        if (bekle("Okudum, Anladım", 40.0)) { cek("ilk_bilgilendirme"); dokun("Okudum, Anladım") }
        not("lobi ${SystemClock.elapsedRealtime() - t0} ms")
        if (!Mode.online) {
            if (rol == "devam") { if (bekle("Adın Ne?", 4.0)) sorun("ad yeniden soruldu") }
            else {
                if (!bekle("Adın Ne?", 60.0)) sorun("ad penceresi açılmadı: ${gorunen().take(300)}")
                cek("ad"); yaz(0, ad); cek("ad_yazildi"); dokun("Başla", tam = true)
                for (k in 0..40) { if (Account.loggedIn) break; delay(250) }
                if (!Account.loggedIn) sorun("ad kabul edilmedi: ${gorunen().take(300)}")
            }
        } else if (!Account.loggedIn) {
            if (!bekle("Hesap Aç", 60.0)) sorun("hesap penceresi açılmadı: ${gorunen().take(300)}")
            cek("hesap")
            // şartlar onaylanmadan açılmamalı
            yaz(0, ad); dokun("Hesap Aç", tam = true)
            if (Account.loggedIn) sorun("şartlar onaylanmadan hesap açıldı")
            // tam eşleşme: kırmızı uyarı da "Kullanım Şartları'nı" içerir, onunla karışmasın
            val kutu = bul("Kullanım Şartları'nı okudum ve kabul ediyorum.", tam = true)
            if (kutu == null) sorun("şart kutusu bulunamadı: ${gorunen().take(400)}") else {
                // kutu yazının solunda
                val b = kutu.boundsInWindow; parmak((b.left - 14 * act.resources.displayMetrics.density).coerceAtLeast(2f), b.center.y); delay(500)
            }
            if (bul("Devam etmek için Kullanım Şartları'nı onayla") != null) sorun("onay kutusu işaretlenmedi")
            dokun("Hesap Aç", tam = true)
            for (k in 0..40) { if (Account.loggedIn) break; delay(250) }
            if (!Account.loggedIn) sorun("hesap açılamadı: ${gorunen().take(400)}")
            cek("hesap_hazir"); dokun("Tamam", tam = true)
        }
        delay(1500); cek("lobi")
        if (rol == "tek" || rol == "ekran" || rol == "yalniz") {
            // lobi pencereleri
            for (n in listOf("Sıralama", "Yenilikler", "Ayarlar").filter { Mode.online || it != "Sıralama" }) if (dokun(n, zorunlu = true, tam = true)) { delay(1500); cek("lobi_$n"); if (!dokun("Kapat", 2.0, tam = true, zorunlu = false) && !dokun("Geri", 2.0, tam = true, zorunlu = false)) geri() }
        }
        oyunaGir()
        if (!oyunda) throw IllegalStateException("oyuna girilemediği için tur durdu")
    }

    private suspend fun oyunaGir() {
        val t = SystemClock.elapsedRealtime()
        if (bul("Bağlantı Yok") != null) {
            sorun("internet varken Bağlantı Yok ekranı"); val b = SystemClock.elapsedRealtime()
            while (bul("Bağlantı Yok") != null && SystemClock.elapsedRealtime() - b < 60_000) delay(300)
        }
        dokun("OYNA", 20.0)
        while (!oyunda && SystemClock.elapsedRealtime() - t < 60_000) delay(200)
        if (!oyunda) { sorun("oyuna girilemedi: ${gorunen().take(300)}"); return }
        // önceki oyunlardan kalan zemin işçisi olmamalı (bellek birikirdi)
        val isci = Thread.getAllStackTraces().keys.count { it.name == "zx-ground" }
        if (isci > 1) sorun("kapanan oyundan $isci zemin işçisi kaldı")
        // HUD gelene dek
        while (!hudda() && SystemClock.elapsedRealtime() - t < 90_000) delay(200)
        not("oyuna giriş ${SystemClock.elapsedRealtime() - t} ms")
        delay(2500); cek("oyun_ilk")
        dokun("Anladım", 4.0, tam = true, zorunlu = false)
        nK = 0
    }

    private val PENCERELER = listOf("Çanta", "Görevler", "Yetenekler", "Karakterler", "Posta", "Mağaza", "Menü").filter { Mode.online || it != "Mağaza" }
    private val MENU = listOf("Klan", "Profil", "Sıralama", "Sezon Bileti", "Görevler", "Karakterler", "Mağaza", "Ayarlar")
        .filter { Mode.online || it !in setOf("Klan", "Sıralama", "Mağaza") }

    /** Bir pencereyi gerçek dokunuşla açar, yakalar, kapatır */
    private suspend fun pencere(ad: String, etiket: String) {
        if (GameSession.hud()[Native.DEAD] > 0.5f) return
        if (!dokun(ad, 4.0, tam = true)) return
        delay(1200); cek("${etiket}_$ad")
        if (ad != "Menü") { if (!dokun("Kapat", 1.5, tam = true, zorunlu = false) && !dokun("Geri", 1.5, tam = true, zorunlu = false)) geri() }
        if (!hudda() && ad != "Menü") { geri(); if (!hudda()) sorun("$ad kapandıktan sonra oyun ekranına dönülmedi: ${gorunen().take(200)}") }
    }

    private suspend fun turla(etiket: String) {
        bot = false
        for (p in PENCERELER.dropLast(1)) pencere(p, etiket)
        for (m in MENU) {
            if (GameSession.hud()[Native.DEAD] > 0.5f) break
            if (!dokun("Menü", 3.0, tam = true)) break
            if (!dokun(m, 3.0, tam = true)) { geri(); continue }
            delay(1300); cek("${etiket}_menu_$m")
            for (i in 0..2) { if (hudda()) break; geri() }
        }
        bot = true
    }

    private suspend fun oldu() {
        if (GameSession.hud()[Native.DEAD] < 0.5f) return
        not("öldü"); delay(1200); cek("olum")
        dokun("Bölgede Yeniden Doğ", 6.0); delay(800)
        if (GameSession.hud()[Native.DEAD] > 0.5f) sorun("yeniden doğulmadı")
    }

    /** Tek oyuncu: [sure] dakika boyunca bot oynar; arada pencereler, ölüm, arka plan, yeniden giriş */
    private suspend fun tek() {
        val sure = act.intent.getStringExtra("dakika")?.toLongOrNull() ?: 12L
        turla("ilk")
        val t0 = SystemClock.elapsedRealtime(); var son = t0; var cekim = t0; var n = 0
        bot = true
        var girildi = false
        while (SystemClock.elapsedRealtime() - t0 < sure * 60_000) {
            delay(500)
            oldu()
            val now = SystemClock.elapsedRealtime()
            if (now - cekim > 15_000) { cekim = now; n++; cek("oynanis_%02d".format(n)) }
            if (now - son > 60_000) { son = now; olcumYaz("oynanis"); val p = prof(); not("DURUM sv=${p.optInt("level")} altin=${p.optLong("gold")} oldurme=${p.optJSONObject("stats")?.optInt("kills")}") }
            if (!girildi && now - t0 > sure * 30_000) {
                girildi = true
                yenidenGir()
                baglanti()
            }
            if (Session.kicked.value != null) { sorun("oyundan atıldı: ${Session.kicked.value}"); delay(3000); oyunaGir(); bot = true }
        }
        olcumYaz("oynanis")
        not("OZET\n" + botOzet())
        bolgeler()
        turla("son")
    }

    /** Lobiye dönüp yeniden girer: ilerleme aynı kalmalı */
    private suspend fun yenidenGir() {
        bot = false
        val a = prof(); val ax = GameSession.hud()
        dokun("Menü", tam = true); dokun("Lobiye Dön"); delay(4000); cek("lobiye_donus")
        oyunaGir()
        val b = prof(); val bx = GameSession.hud()
        for (k in listOf("level", "xp", "gold", "gems", "name")) if (if (k == "name") a.optString(k) != b.optString(k) else b.optLong(k) < a.optLong(k) && b.optInt("level") <= a.optInt("level")) sorun("çıkıp girince $k değişti: ${a.opt(k)} → ${b.opt(k)}")
        val d = kotlin.math.hypot(ax[Native.PX] - bx[Native.PX], ax[Native.PY] - bx[Native.PY])
        if (d > 300) sorun("çıkıp girince başka yerde: $d px")
        bot = true
    }

    /** İnternet kopması (45 sn), kısa ve uzun arka plan. ISTEK satırlarını CI betiği uygular (emulator.py). */
    private suspend fun baglanti() {
        val lv = prof().optInt("level")
        if (!Mode.online) {
            // çevrimdışı: internet hiç yok; yalnız arka plan sınanır
            not("ISTEK arka 12"); delay(20_000)
            if (!oyunda) { sorun("12 sn arka planda kalınca oyundan düştü"); oyunaGir() } else cek("arka_plandan_donus")
            not("ISTEK arka 90"); delay(100_000); cek("uzun_arka_plan")
            if (!oyunda || !hudda()) sorun("90 sn arka plandan sonra oyun ekranı yok: ${gorunen().take(200)}")
            if (prof().optInt("level") < lv) sorun("arka plandan sonra seviye geri gitti")
            bot = true
            return
        }
        not("ISTEK ag_kapat")
        if (!bekle("Bağlantı Koptu", 75.0)) sorun("internet kapalıyken 75 sn'de uyarı çıkmadı (durum ${Session.state.value})") else cek("baglanti_koptu")
        val sim = Session.simTime; delay(3000)
        if (Session.simTime != sim) sorun("bağlantı yokken dünya ilerledi")
        not("ISTEK ag_ac")
        val t = SystemClock.elapsedRealtime()
        while (Session.state.value == Session.State.Lost && SystemClock.elapsedRealtime() - t < 60_000) delay(300)
        if (Session.state.value != Session.State.Live) { sorun("internet gelince oyun sürmedi (${Session.state.value}, ${Session.kicked.value})"); oyunaGir() }
        else { not("bağlantı ${SystemClock.elapsedRealtime() - t} ms sonra geri geldi"); delay(1500); cek("baglanti_geldi") }
        not("ISTEK arka 12"); delay(20_000)
        if (!oyunda) { sorun("12 sn arka planda kalınca oyundan düştü: ${Session.kicked.value}"); oyunaGir() } else cek("arka_plandan_donus")
        not("ISTEK arka 38"); delay(48_000); cek("uzun_arka_plan")
        if (oyunda && hudda()) not("38 sn arka plandan sonra oyun sürüyor") else oyunaGir()
        if (prof().optInt("level") < lv) sorun("arka plandan sonra seviye geri gitti")
        bot = true
    }

    // ----------------------------------------------------------------- iki oyuncu
    private val oteki get() = Online.nearest(3000f)

    private suspend fun ikili() {
        // karşı oyuncu gelene dek kampta bekle
        val t0 = SystemClock.elapsedRealtime()
        while (Online.playerCount.intValue < 2 && SystemClock.elapsedRealtime() - t0 < 240_000) delay(500)
        if (Online.playerCount.intValue < 2) { sorun("öteki oyuncu görünmedi: ${Online.status.value}"); return }
        not("öteki oyuncu bağlandı (${SystemClock.elapsedRealtime() - t0} ms), rol: ${Online.role.value}, ping ${Online.ping()} ms")
        val t1 = SystemClock.elapsedRealtime()
        while (oteki == null && SystemClock.elapsedRealtime() - t1 < 60_000) delay(500)
        val o = oteki ?: run { sorun("öteki oyuncunun konumu gelmedi"); return }
        not("öteki görünüyor: ${o.name} ${o.dist.toInt()} px")
        delay(2000); cek("yanyana")
        if (rol == "a") delay(1500) else delay(6000)
        // sohbet 5. seviyede açılır: kural sınanır
        Online.send("global", "merhaba")?.let { not("sohbet: $it") }
        // takas: a ister, b kabul eder
        val once = envanter()
        if (rol == "a") {
            if (!takasTusu()) { sorun("takas tuşu görünmüyor (uzaklık ${o.dist.toInt()})"); Online.requestTrade(o.uid) }
            delay(1500); cek("takas_bekliyor")
            takasEkrani()
        } else {
            val t = SystemClock.elapsedRealtime()
            while (Online.tradeRequest.value == null && SystemClock.elapsedRealtime() - t < 90_000) delay(300)
            if (Online.tradeRequest.value == null) sorun("takas isteği gelmedi") else { cek("takas_istegi"); dokun("Kabul", tam = true); takasEkrani() }
        }
        delay(8000)  // iptalde emanetteki eşya sunucudan birkaç saniyede geri gelir
        not("takas öncesi $once"); not("takas sonrası ${envanter()}")
        olcumYaz("ikili")
        // birlikte oynama: ev sahibi/katılımcı zombileri
        bot = true
        val sure = (act.intent.getStringExtra("dakika")?.toLongOrNull() ?: 4L) * 60_000
        val t2 = SystemClock.elapsedRealtime(); var n = 0; var son = t2
        while (SystemClock.elapsedRealtime() - t2 < sure) {
            delay(500); oldu()
            val now = SystemClock.elapsedRealtime()
            if (now - son > 20_000) { son = now; n++; cek("birlikte_%02d".format(n)); not("DURUM rol=${Online.role.value} ping=${Online.ping()} oyuncu=${Online.playerCount.intValue} uzaklik=${oteki?.dist?.toInt()} sv=${prof().optInt("level")}") }
            if (Session.kicked.value != null) { sorun("atıldı: ${Session.kicked.value}"); break }
        }
        olcumYaz("birlikte")
        savas()
    }

    // ----------------------------------------------------------------- hazır durumlar (yalnız yerel arka uç)
    /** Lobiye döner, kaydı yerel arka uçta değiştirir ([x],[y] karo), yeniden girer */
    private suspend fun hazirla(seviye: Int, x: Float, y: Float, silah: String, zirh: String, ek: JSONObject = JSONObject()): Boolean {
        bot = false
        // lobideyken geri tuşu uygulamadan çıkar: yalnız oyundayken basılır
        for (i in 0..3) { if (!oyunda || hudda()) break; geri() }
        oldu()
        // yavaş emülatörde pencere geç açılabilir: lobiye dönene dek yeniden dener
        for (i in 0..5) {
            if (!oyunda) break
            if (dokun("Menü", 6.0, tam = true, zorunlu = false)) dokun("Lobiye Dön", 6.0, zorunlu = false)
            for (j in 0..20) { if (!oyunda) break; delay(250) }
        }
        if (oyunda) sorun("lobiye dönülemedi: ${gorunen().take(200)}")
        delay(5000)
        val k = ek.put("level", seviye).put("xp", 0).put("gold", 20_000).put("gems", 2_000).put("city_entered", true)
            .put("last_pos", org.json.JSONArray().put((x * 64).toDouble()).put((y * 64).toDouble()))
        val eq = JSONObject().put("weapon", silah)
        for ((a, b) in listOf("helmet" to "helm", "jacket" to "jacket", "pants" to "pants", "boots" to "boots")) eq.put(a, "${b}_$zirh")
        val kod = kotlinx.coroutines.withContext(Dispatchers.IO) {
            runCatching {
                if (!Mode.online) {
                    // kayıt telefondaki dosyadır
                    val f = java.io.File(act.filesDir, "save_${LocalServer.SERVER}.json"); val o = JSONObject(f.readText())
                    for (a in k.keys()) o.put(a, k.get(a))
                    val e = o.optJSONObject("eq") ?: JSONObject(); for (a in eq.keys()) e.put(a, eq.get(a))
                    o.put("eq", e); f.writeText(o.toString())
                    return@runCatching 200
                }
                val c = java.net.URL(com.zenvex.online.BuildConfig.SB_URL.trimEnd('/') + "/deneme/hazirla").openConnection() as java.net.HttpURLConnection
                c.requestMethod = "POST"; c.doOutput = true
                c.outputStream.use { it.write(JSONObject().put("ad", Account.name.value).put("kayit", k).put("eq", eq).toString().toByteArray()) }
                c.responseCode
            }.getOrElse { sorun("hazırla: $it"); 0 }
        }
        if (kod != 200) { sorun("kayıt hazırlanamadı ($kod)"); oyunaGir(); return false }
        oyunaGir()
        val lv = prof().optInt("level")
        if (lv < seviye) sorun("hazırlanan seviye gelmedi: $lv")
        tohum = -(kotlin.math.abs(tohum) + 1)  // yeni kayda yeni bot; görev yerine bulunduğu yerde avlanır
        return oyunda
    }

    /** Üst bölgeler: her bölgede 40. seviye oyuncuyla kısa oyun (görüntü, kare süresi, bellek), motosiklet ve araba */
    private suspend fun bolgeler() {
        val yer = listOf(Triple("sehir", 238f, 100f), Triple("yanik", 455f, 240f), Triple("col", 250f, 500f), Triple("bataklik", 95f, 515f), Triple("liman", 480f, 560f), Triple("cephe", 750f, 250f))
        for ((i, b) in yer.withIndex()) {
            val (ad, x, y) = b
            if (!hazirla(40, x, y, listOf("w_ak47", "w_sniper", "w_rpg", "w_katana", "w_uzi", "w_effigy")[i], if (i % 2 == 0) "military" else "titan",
                    JSONObject().put("veh_eq", if (i % 2 == 0) "veh_moto" else "veh_car"))) continue
            nK = 0
            delay(1500); cek("bolge_$ad")
            bot = true
            for (k in 1..3) { delay(6000); cek("bolge_${ad}_$k"); oldu() }
            olcumYaz("bolge_$ad"); bot = false
            // araç: çantadaki tuş yerine aynı komut
            not("araç: " + GameSession.cmd("veh_ride"))
            delay(1800); cek("arac_$ad")
        }
    }

    /** İki oyuncu Cephe'de: oyuncu savaşı, sonra aynı klanda dost ateşi olmaz, klan sohbeti */
    private suspend fun savas() {
        if (!hazirla(30, if (rol == "a") 750f else 753f, 250f, "w_ak47", "military")) return
        val t = SystemClock.elapsedRealtime()
        while (oteki == null && SystemClock.elapsedRealtime() - t < 240_000) delay(500)
        if (oteki == null) { sorun("cephede öteki oyuncu görünmedi"); return }
        delay(3000); cek("cephe_yanyana")
        // savaş: birbirlerine doğru ateş
        val can0 = GameSession.hud()[Native.HP]
        nisan = true
        var enAz = can0; val t1 = SystemClock.elapsedRealtime(); var oldum = false
        // iki emülatör aynı anda hazır olmaz: 25 sn, hasar gelmediyse öteki de ateşe başlayana dek 75 sn
        while (SystemClock.elapsedRealtime() - t1 < (if (enAz < can0) 25_000 else 75_000)) {
            delay(250); enAz = minOf(enAz, GameSession.hud()[Native.HP])
            if (SystemClock.elapsedRealtime() - t1 in 5_000..5_400) cek("oyuncu_savasi")
            if (GameSession.hud()[Native.DEAD] > 0.5f) { oldum = true; break }
        }
        nisan = false
        not("oyuncu savaşı: can $can0 → en az $enAz, öldü=$oldum, öldürme=${prof().optJSONObject("stats")?.opt("pvp")}")
        if (enAz >= can0) sorun("oyuncu savaşında hiç hasar alınmadı")
        delay(2500); oldu()
        // klan
        val ad = "DenemeKlan"
        if (rol == "a") {
            Account.createClan(ad, 0xFF3A7BD5.toInt()) { it?.let { h -> sorun("klan kurulamadı: $h") } }
            delay(2500)
            Account.clanInvite("DenemeBora") { r -> not("davet: " + r.fold({ it }, { "HATA ${it.message}" })) }
            delay(12_000)
        } else {
            delay(8000)
            var id = 0L
            Account.clanInvites { r -> r.onSuccess { a -> not("davetler: $a"); id = a.optJSONObject(0)?.let { o -> o.optLong("clan_id", o.optLong("id")) } ?: 0L } }
            delay(2000)
            if (id == 0L) sorun("klan daveti gelmedi") else Account.joinClan(id) { it?.let { h -> sorun("klana girilemedi: $h") } }
            delay(2500)
        }
        dokun("Menü", 3.0, tam = true); dokun("Klan", 3.0, tam = true); delay(2000); cek("klan"); for (i in 0..2) { if (hudda()) break; geri() }
        Online.send("clan", "selam klan")?.let { not("klan sohbeti: $it") }
        delay(4000)
        val s = Online.send("global", "merhaba dünya"); if (s != null) not("genel sohbet: $s")
        delay(3000); dokun("Genel Sohbet", 3.0, zorunlu = false); delay(1500); cek("sohbet"); geri()
    }

    private fun envanter(): String {
        val s = GameSession.ui("inventory").optJSONArray("slots") ?: return ""
        val m = java.util.TreeMap<String, Int>()
        for (i in 0 until s.length()) s.optJSONObject(i)?.let { m.merge(it.optString("id"), it.optInt("count", 1)) { a, b -> a + b } }
        return "altın=${prof().optLong("gold")} $m"
    }

    /** Oyun alanındaki takas tuşuna gerçek dokunuş (tuvalde çizildiği için yeri alanlardan okunur) */
    private suspend fun takasTusu(): Boolean {
        fun ara(v: android.view.View): GameView? = when (v) {
            is GameView -> v
            is android.view.ViewGroup -> (0 until v.childCount).firstNotNullOfOrNull { ara(v.getChildAt(it)) }
            else -> null
        }
        val g = ara(act.window.decorView) ?: return false
        fun oku(o: Any, ad: String): Any? = o.javaClass.getDeclaredField(ad).apply { isAccessible = true }.get(o)
        val son = SystemClock.elapsedRealtime() + 15_000
        while (SystemClock.elapsedRealtime() < son) {
            val b = oku(g, "btnTrade")!!
            if (oku(b, "visible") == true) {
                val r = oku(b, "r") as android.graphics.RectF; val k = oku(g, "touchK") as Float
                parmak(r.centerX() / k, r.centerY() / k); delay(800)
                if (Online.trade.value != null) return true
            }
            delay(300)
        }
        return false
    }

    private suspend fun takasEkrani() {
        val t = SystemClock.elapsedRealtime()
        while ((Online.trade.value?.tid ?: 0L) == 0L && SystemClock.elapsedRealtime() - t < 90_000) delay(300)
        val tr = Online.trade.value
        if (tr == null || tr.tid == 0L) { sorun("takas açılmadı (tid yok)"); return }
        delay(1000); cek("takas_bos")
        val s = GameSession.ui("inventory").optJSONArray("slots")
        val i = (0 until (s?.length() ?: 0)).firstOrNull { k -> s?.optJSONObject(k)?.let { it.optInt("count", 1) >= 1 } == true }
        if (i != null) {
            val e = s!!.getJSONObject(i)
            // oyuncu gibi: çantadaki eşyaya dokunur (üstünde adedi yazar)
            dokun(e.optInt("count", 1).toString(), 6.0, tam = true, zorunlu = false); delay(1000)
            if (Online.trade.value?.mine.isNullOrEmpty()) { sorun("takasta eşyaya dokununca teklife eklenmedi"); Online.setTradeItems(listOf(Online.TradeItem(e.optString("id"), 1))) }
        } else not("takas: çanta boş")
        delay(4500); cek("takas_teklif")
        if (rol == "b") delay(2500)
        for (k in 0..5) { if (Online.trade.value?.myOk != false) break; dokun("Onayla", 5.0, tam = true, zorunlu = false); delay(2500) }
        cek("takas_hazir")
        val t2 = SystemClock.elapsedRealtime()
        while (Online.trade.value != null && SystemClock.elapsedRealtime() - t2 < 30_000) delay(300)
        if (Online.trade.value != null) { sorun("takas 30 sn'de bitmedi: ${Online.trade.value}"); Online.cancelTrade() }
        for (k in 0..2) { if (hudda()) break; geri() }
    }

}
