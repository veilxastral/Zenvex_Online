package com.zenvex.online.game

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Random

/**
 * Çevrimdışı oyunun "sunucusu": çevrimiçi sürümde veritabanının yanıtladığı `zx_*` sorularını telefonda yanıtlar. İstemci
 * kodu iki biçimde de aynıdır ([com.zenvex.online.net.Supa.rpcSync] isteği buraya yollar). Kurallar supabase/migrations
 * içindeki asıllarıyla aynıdır; tek oyuncuda anlamı değişenler (üs sahipliği, etkinlik sırası) docs/34'te yazılıdır.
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
        runCatching {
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
            "zx_save3" -> { runCatching { save = JSONObject(a.optString("p_data")) }; """{"ok":true}""" }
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
            .put("avatar", st.optInt("avatar", 1)).put("frame", st.optString("frame")).put("photo", st.optString("photo"))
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

    // ------------------------------------------------------------------ takvim: sezon ve etkinlik (docs/31)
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
        val total = (from + 1..to.coerceAtMost(60)).sumOf { l -> (when { l <= 10 -> 25; l <= 20 -> 50; l <= 30 -> 100; l <= 40 -> 150; else -> 250 }).toInt() }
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
