package com.zenvex.online.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class I18nTest {
    private val dir = File("src/main/assets/i18n")
    private fun load(code: String) = I18n.parse(File(dir, "$code.json").readText())
    private val ph = Regex("\\{(\\d+)\\}")

    @Test fun everyLanguageCoversTheCatalogWithMatchingPlaceholders() {
        val catalog = org.json.JSONArray(File(dir, "catalog.json").readText()).let { a -> List(a.length()) { a.getString(it) } }
        for (code in I18n.LANGS.keys - "tr") {
            val m = load(code)
            val missing = catalog.filter { it !in m }
            assertTrue("$code eksik: ${missing.take(5)}", missing.isEmpty())
            for (k in catalog) {
                val a = ph.findAll(k).map { it.value }.sorted().toList()
                val b = ph.findAll(m.getValue(k)).map { it.value }.sorted().toList()
                assertEquals("$code yer tutucu: $k", a, b)
            }
        }
    }

    @Test fun translatesExactAndTemplatedStrings() {
        I18n.install("en", load("en"))
        assertEquals("Settings", I18n.t("Ayarlar"))
        assertEquals("Level 7 required", I18n.t("Seviye 7 gerekli"))
        assertEquals("You killed Bob!", I18n.t("Bob oyuncusunu öldürdün!"))
        assertEquals("  Settings\n", I18n.t("  Ayarlar\n"))
        assertEquals("bilinmeyen metin xyz", I18n.t("bilinmeyen metin xyz"))
        I18n.install("tr", emptyMap())
        assertEquals("Ayarlar", I18n.t("Ayarlar"))
    }

    /** Sunucunun parçalı kurduğu metinler (klan kaydı, posta): şablonlar doğru eşleşmeli */
    @Test fun translatesServerTexts() {
        I18n.install("en", load("en"))
        val log = com.zenvex.online.ui.clanLogText("Bozkurt depoya 30× wood bıraktı", mapOf("wood" to "Odun"))
        assertEquals("Bozkurt depoya 30× Odun bıraktı", log)
        assertEquals("Bozkurt left 30× Wood in the depot", I18n.t(log))
        assertEquals("Ali muted Veli for 1 hour", I18n.t("Ali, Veli adlı üyeyi 1 saat susturdu"))
        assertEquals("Clan Level 5: Castle", I18n.t("Klan Seviye 5: Kale"))
        assertEquals("Blood Moon: Rank 2!", I18n.t("Kan Ayı: 2. Sıra!"))
        assertEquals("Legend #1", I18n.t("Efsane #1"))
        assertEquals("Level Champion #1", I18n.t("Seviye Şampiyonu #1"))
        assertEquals("Server #1 => Deep Forest", I18n.t("Sunucu #1 => Derin Orman"))
        assertEquals("At the workbench · In bag 3", I18n.t("Tezgâhta · Çantada 3"))
        I18n.install("tr", emptyMap())
    }

    @Test fun arabicIsRtlAndOthersAreNot() {
        I18n.install("ar", load("ar"))
        assertTrue(I18n.rtl)
        assertNotEquals("Ayarlar", I18n.t("Ayarlar"))
        I18n.install("de", load("de"))
        assertTrue(!I18n.rtl)
        I18n.install("tr", emptyMap())
    }

    @Test
    fun yuzde_isareti_oteki_dillerde_sona_gecer() {
        assertEquals("+10% → +27%", I18n.percent("+%10 → +%27"))
        assertEquals("70%", I18n.percent("%70"))
        assertEquals("12,5%", I18n.percent("%12,5"))
        // zaten doğru yazılmış olan değişmez
        assertEquals("10% Off", I18n.percent("10% Off"))
        assertEquals("0/25", I18n.percent("0/25"))
    }

    @Test
    fun gorev_odulu_ayrac_icinde_cevrilir() {
        I18n.install("en", mapOf("İşte bu! Çok iyi, evlat." to "That's it! Very good, kid.", "+{0} altın" to "+{0} gold", "Bandaj" to "Bandage"))
        try { assertEquals("That's it! Very good, kid. (+20 gold, +40 XP, 2× Bandage)", I18n.t("İşte bu! Çok iyi, evlat. (+20 altın, +40 XP, 2× Bandaj)")) }
        finally { I18n.install("tr", emptyMap()) }
    }

    @Test
    fun sayilar_dile_gore_ayrilir() {
        try {
            I18n.install("tr", emptyMap())
            assertEquals("20.000", I18n.num(20_000)); assertEquals("123,4 B", I18n.money(123_400)); assertEquals("1,25 Mr", I18n.money(1_250_000_000))
            I18n.install("en", emptyMap())
            assertEquals("20,000", I18n.num(20_000)); assertEquals("123.4 K", I18n.money(123_400)); assertEquals("1.25 B", I18n.money(1_250_000_000))
            I18n.install("fr", emptyMap())
            assertEquals("20\u00A0000", I18n.num(20_000))
        } finally { I18n.install("tr", emptyMap()) }
    }

    @Test
    fun ganimet_yazisi_cevrilir() {
        I18n.install("en", mapOf("Kemik" to "Bone"))
        try { assertEquals("+1 Bone", I18n.t("+1 Kemik")) } finally { I18n.install("tr", emptyMap()) }
    }
}
