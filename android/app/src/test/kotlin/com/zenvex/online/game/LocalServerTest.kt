package com.zenvex.online.game

import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneOffset

/** Çevrimdışı sürümün telefondaki sunucusu: takvim, posta, etkinlik hedefleri, üsler, siparişler ve kayıt dosyası */
class LocalServerTest {
    private lateinit var dir: File
    private var now = at(2026, 12, 25, 12)
    private var save = JSONObject()

    private fun at(y: Int, m: Int, d: Int, h: Int = 0) = LocalDateTime.of(y, m, d, h, 0).toInstant(ZoneOffset.ofHours(3)).toEpochMilli()

    @Before fun start() {
        Mode.force = false
        dir = File.createTempFile("yerel", "").apply { delete(); mkdirs() }
        LocalServer.clock = { now }
        LocalServer.readSave = { save.toString() }
        LocalServer.rnd = java.util.Random(7)
        LocalServer.init(dir, "")
        call("zx_register", "p_name" to "Deniz")
    }

    @After fun end() { Mode.force = null; LocalServer.clock = System::currentTimeMillis; dir.deleteRecursively() }

    private fun raw(fn: String, vararg kv: Pair<String, Any>) = LocalServer.call(fn, JSONObject().apply { kv.forEach { put(it.first, it.second) } })
    private fun call(fn: String, vararg kv: Pair<String, Any>) = JSONObject(raw(fn, *kv))
    private fun mails() = JSONArray(raw("zx_mail_list")).let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
    private fun refused(fn: String, vararg kv: Pair<String, Any>): String {
        try { raw(fn, *kv) } catch (e: LocalServer.Refuse) { return e.message.orEmpty() }
        fail("$fn reddedilmeliydi"); return ""
    }
    private fun saved(vararg kv: Pair<String, Any>) {
        kv.forEach { save.put(it.first, it.second) }
        call("zx_save3", "p_data" to save.toString())
    }

    @Test fun firstStart() {
        val p = call("zx_login")
        assertEquals("Deniz", p.optString("name")); assertEquals(1, p.optInt("level")); assertFalse(p.optBoolean("admin"))
        assertEquals("karşılama postası", 1, mails().size)
        val id = mails()[0].optLong("id")
        assertEquals(2, call("zx_mail_claim", "p_mail" to id).optJSONArray("items")!!.length())
        refused("zx_mail_claim", "p_mail" to id)
        refused("zx_rename", "p_name" to "ab")
        refused("zx_clan_create", "p_name" to "x")
    }

    /** Sezon adları ve sırası Rust tablosuyla (dolayısıyla SQL takvimiyle) aynı; 2028'de de aylar döner */
    @Test fun seasonsFollowTheCalendar() {
        assertEquals(1, call("zx_pass_state").optInt("season"))
        val names = Regex("season!\\((\\d+), \"([^\"]+)\", \"(\\d{4})-(\\d{2})-01\"").findAll(File("../../rust/zenvex_core/src/seasons.rs").readText()).toList()
        assertEquals(12, names.size)
        for (y in listOf(2027, 2028)) for (g in names) {
            val (id, n, _, m) = g.destructured
            now = at(y, m.toInt(), 1)
            val s = call("zx_pass_state")
            assertEquals(id.toInt(), s.optInt("season")); assertEquals("Sezon $id: $n", s.optString("name"))
            now = s.optLong("ends") - 1
            assertEquals(id.toInt(), call("zx_pass_state").optInt("season"))
        }
    }

    @Test fun calendarMails() {
        now = at(2026, 12, 30); mails()
        assertTrue(mails().any { it.optString("title") == "Sezon Bitiyor" })
        now = at(2027, 1, 1, 9)
        assertEquals(1, mails().count { it.optString("title") == "Yeni Sezon Başladı" })
        now = at(2027, 1, 15, 1); call("zx_heartbeat"); call("zx_heartbeat")
        assertEquals("tek duyuru", 1, mails().count { it.optString("title").startsWith("Yeni Etkinlik") })
        assertEquals(0, call("zx_heartbeat").optInt("unread"))
    }

    @Test fun eventGoals() {
        assertEquals("base_storm", call("zx_event_current").optString("next_kind"))
        now = at(2027, 1, 16)
        assertTrue(call("zx_event_current").optBoolean("active"))
        call("zx_event_score", "p_points" to 599)
        assertFalse(call("zx_event_board").optJSONArray("goals")!!.getJSONObject(0).optBoolean("done"))
        // tek seferde birkaç hedef: her birinin ödülü bir kez gelir
        call("zx_event_score", "p_points" to 8_000)
        val got = mails().filter { it.optString("title") == "Üs Fırtınası: Hedef Tamam" }
        assertEquals(3, got.size); assertEquals(900, got.sumOf { it.optInt("gems") })
        call("zx_event_score", "p_points" to 1)
        assertEquals(3, mails().count { it.optString("title") == "Üs Fırtınası: Hedef Tamam" })
        assertEquals("Üs Fırtınası Savaşçısı", call("zx_login").optJSONArray("titles")!!.getJSONObject(0).optString("name"))
        assertEquals("Üs Fırtınası Savaşçısı", call("zx_title_set", "p_kind" to "ev:base_storm").optJSONObject("title")!!.optString("name"))
        now += 31 * 86_400_000L
        assertEquals("ev_base_weapon", JSONArray(raw("zx_expired_items")).optString(0))
        assertEquals(0, JSONArray(raw("zx_expired_items")).length())
        assertTrue("unvanın süresi doldu", call("zx_login").isNull("title"))
        assertFalse(call("zx_event_board").optBoolean("active"))
    }

    @Test fun levelGemsAndCards() {
        saved("level" to 12, "gold" to 25_000)
        assertEquals(9 * 25 + 2 * 50, call("zx_level_gems").optInt("gems"))
        assertEquals(0, call("zx_level_gems").optInt("gems"))
        val r = call("zx_char_pull", "p_count" to 10)
        assertEquals(10, r.optJSONArray("results")!!.length()); assertEquals(20_000, r.optInt("cost"))
        saved("gold" to 100)
        refused("zx_char_pull", "p_count" to 1)
    }

    @Test fun passGems() {
        now = at(2027, 1, 10)
        saved("pass" to JSONObject().put("season", 2).put("xp", 4_999))
        refused("zx_pass_claim", "p_tier" to 5, "p_premium" to false)
        saved("pass" to JSONObject().put("season", 2).put("xp", 5_000))
        assertEquals(15, call("zx_pass_claim", "p_tier" to 5, "p_premium" to false).optInt("gems"))
        refused("zx_pass_claim", "p_tier" to 5, "p_premium" to false)
        refused("zx_pass_claim", "p_tier" to 3, "p_premium" to true)
        now = at(2027, 2, 2)
        refused("zx_pass_claim", "p_tier" to 5, "p_premium" to false)
    }

    @Test fun vehicleOrders() {
        call("zx_vehicle_order", "p_kind" to 0); call("zx_vehicle_order", "p_kind" to 1)
        refused("zx_vehicle_order", "p_kind" to 0)
        now += 11 * 60_000L
        assertEquals(1, JSONArray(raw("zx_vehicle_orders")).length())
        assertTrue(mails().any { it.optString("title") == "Motosiklet Hazır!" })
        now += 20 * 60_000L
        assertEquals(1, call("zx_notify", "p_since" to now - 1).optJSONArray("mails")!!.length())
    }

    @Test fun basesPayAndReturnToTheState() {
        refused("zx_base_capture", "p_base" to 4)
        saved("level" to 10)
        val b = call("zx_base_capture", "p_base" to 4).optJSONArray("bases")!!
        assertEquals(50, b.length()); assertEquals(LocalServer.ID, b.getJSONObject(4).optLong("owner"))
        refused("zx_base_capture", "p_base" to 4)
        val shown = b.getJSONObject(4)
        now = shown.optLong("end")
        val after = call("zx_bases").optJSONArray("bases")!!.getJSONObject(4)
        assertEquals(LocalServer.ID, after.optLong("owner"))
        val first = mails().first { it.optString("title") == "Devlet Üssü 5: Ganimet" }.optJSONArray("items")!!.getJSONObject(0)
        assertEquals("haritada görünen ödül gelir", shown.optString("reward"), first.optString("id")); assertEquals(shown.optInt("n"), first.optInt("n"))
        // günler sonra: kalan üç ödül tek postada, üs devlete döner
        now += 3 * 86_400_000L
        assertEquals(0L, call("zx_bases").optJSONArray("bases")!!.getJSONObject(4).optLong("owner"))
        assertEquals(2, mails().count { it.optString("title") == "Devlet Üssü 5: Ganimet" })
        now += 86_400_000L; call("zx_bases")
        assertEquals(2, mails().count { it.optString("title") == "Devlet Üssü 5: Ganimet" })
    }

    @Test fun mailboxKeepsStarred() {
        val id = mails()[0].optLong("id")
        raw("zx_mail_favorite", "p_mail" to id, "p_on" to true)
        now += 40 * 86_400_000L
        assertTrue(mails().any { it.optLong("id") == id })
        raw("zx_mail_remove", "p_mail" to id)
        assertFalse(mails().any { it.optLong("id") == id })
    }

    /** Yazım yarıda kesilip dosya bozulsa da bir önceki durumla açılır */
    @Test fun survivesABrokenFile() {
        call("zx_rename", "p_name" to "Deniz2")
        File(dir, "yerel.json").writeText("{\"name\":\"De")
        LocalServer.init(dir, "")
        assertEquals("Deniz", call("zx_login").optString("name"))
    }

    /** Çevrimiçi kaydın kopyasıyla başlayınca eski seviyelerin elması yeniden verilmez, kaplamalar kalır */
    @Test fun adoptsTheOnlineCopy() {
        LocalServer.init(File(dir, "2").apply { mkdirs() }, "")
        LocalServer.adopt("""{"level":20,"cosmetics":["sk_gold"]}""")
        call("zx_register", "p_name" to "Eski")
        assertEquals(0, call("zx_level_gems").optInt("gems"))
        assertEquals("sk_gold", call("zx_skins").optJSONArray("owned")!!.optString(0))
    }

    @Test fun soloWording() {
        I18n.install("tr", emptyMap())
        assertEquals("Senin Üssün", I18n.t("Klanının Üssü"))
        assertEquals("Doğu Cephesi Üssü 4 · Sv 46 · Senin Üssün", I18n.t("Doğu Cephesi Üssü 4 · Sv 46 · Klanının Üssü"))
        assertTrue(I18n.t("Öğretici bitti. Sohbet açıldı; yalnız değilsin. Yolun açık olsun! (+100 altın)").endsWith("Yolun açık olsun! (+100 altın)"))
        assertEquals("Bandaj", I18n.t("Bandaj"))
        Mode.force = true
        assertEquals("Klanının Üssü", I18n.t("Klanının Üssü"))
    }
}
