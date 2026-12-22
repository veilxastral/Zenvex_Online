package com.zenvex.online.game

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** Sezon renkleri Kotlin'de ve Rust'ta aynı olmalı (seasons.rs kaynağından okunur). */
class SeasonsTest {
    @Test fun themesMatchRust() {
        val src = File("../../rust/zenvex_core/src/seasons.rs").readText()
        val rust = Regex("season!\\((\\d+), \"[^\"]+\", \"[^\"]+\", 0x([0-9A-F]{6}), 0x([0-9A-F]{6})").findAll(src)
            .associate { m -> m.groupValues[1].toInt() to Seasons.Theme(m.groupValues[2].toInt(16), m.groupValues[3].toInt(16)) }
        assertEquals((2..13).toSet(), rust.keys)
        assertEquals(rust, Seasons.THEMES - 1)
    }

    @Test fun numberReadsFrameAndSkinIds() {
        assertEquals(5, Seasons.number("season5"))
        assertEquals(12, Seasons.number("sk_s12"))
        assertEquals(2, Seasons.number("vs_s02"))
        assertEquals(0, Seasons.number("sk_shadow"))
        assertEquals(0, Seasons.number("season99"))
    }
}
