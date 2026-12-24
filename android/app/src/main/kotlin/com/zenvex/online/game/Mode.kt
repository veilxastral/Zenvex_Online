package com.zenvex.online.game

/**
 * Oyunun çalışma biçimi. Çevrimiçi kapalıyken (backend.properties ONLINE=false) hesap, internet ve sunucu gerekmez:
 * sunucunun yanıtladığı her şeyi [LocalServer] telefonda yanıtlar, başka oyuncu isteyen ekranlar gösterilmez (docs/34).
 */
object Mode {
    /** yalnız testler: iki biçimin ekranları aynı derlemede denenir */
    @Volatile internal var force: Boolean? = null
    val online: Boolean get() = force ?: com.zenvex.online.BuildConfig.ONLINE
}
