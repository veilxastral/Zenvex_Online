package com.zenvex.online.game

/**
 * Sezon renkleri (Sezon 1 ve 2027'nin 12 aylık sezonu). Rust tarafındaki seasons.rs ile aynı olmalı (SeasonsTest denetler).
 * Bilet ekranı, profil çerçevesi ("season5") ve bilet kaplamaları ("sk_s05" karakter, "vs_s05" araç) bu renklerle çizilir;
 * yeni sezon için ayrıca görsel gerekmez. assets/ui/frame_season5.png konursa çerçevede o görsel kullanılır.
 */
object Seasons {
    data class Theme(val color: Int, val accent: Int)

    val THEMES: Map<Int, Theme> = mapOf(
        1 to Theme(0xB05AFF, 0x3AF0E0),
        2 to Theme(0x5FC8FF, 0xE8FAFF),
        3 to Theme(0x9AA8C8, 0xF2F6FF),
        4 to Theme(0x7ED83A, 0xE4FF8A),
        5 to Theme(0xE0622A, 0xFFC27A),
        6 to Theme(0x7F93A6, 0xD8E6F2),
        7 to Theme(0xE0B050, 0xFFF0B8),
        8 to Theme(0xFF4A3A, 0xFFD23A),
        9 to Theme(0xC8782A, 0xFFE07A),
        10 to Theme(0xB06A3A, 0x7FE0C8),
        11 to Theme(0x9A4AE0, 0xFF9A3A),
        12 to Theme(0x2F9A78, 0xB8F0A0),
        13 to Theme(0x3A5AE0, 0xFFD86A),
    )

    fun theme(n: Int): Theme = THEMES[n] ?: THEMES.getValue(1)

    /** "season5" → 5, "sk_s05" / "vs_s05" → 5, diğerleri 0 */
    fun number(id: String): Int {
        val d = when {
            id.startsWith("season") -> id.substring(6)
            id.startsWith("sk_s") || id.startsWith("vs_s") -> id.substring(4)
            else -> return 0
        }
        return d.toIntOrNull()?.takeIf { it in THEMES } ?: 0
    }
}
