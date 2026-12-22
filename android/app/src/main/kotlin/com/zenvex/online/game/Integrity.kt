package com.zenvex.online.game

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Debug
import java.security.MessageDigest

/**
 * Kurcalama koruması: APK'nın imza sertifikası beklenen parmak iziyle eşleşmezse (yeniden paketlenmiş / değiştirilmiş APK)
 * ya da sürüm derlemesine hata ayıklayıcı bağlanmışsa çevrimiçi özellikler kapanır. Sunucu ayrıca her isteği hesap anahtarıyla doğrular.
 */
object Integrity {
    /**
     * Kabul edilen imza sertifikaları (SHA-256): derlemeyi imzalayan anahtardan hesaplanır (app/build.gradle.kts), Play imzası
     * varsa o da eklenir. Böylece mağaza anahtarıyla imzalanan sürüm de çevrimiçi oynar.
     */
    private val expected: Set<String> = com.zenvex.online.BuildConfig.CERT_SHA256.split(',').filter { it.isNotBlank() }.toSet()

    @Volatile var ok = true
        private set
    @Volatile var reason = ""
        private set

    fun check(ctx: Context) {
        val sig = runCatching { signingSha256(ctx) }.getOrDefault(emptyList())
        val debuggable = (ctx.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        ok = when {
            // yerel hata ayıklama derlemesinde anahtar parmak izi bilinmeyebilir; yayın sürümünde boş liste asla kabul edilmez
            expected.isEmpty() && com.zenvex.online.BuildConfig.DEBUG -> true
            sig.none { it in expected } -> { reason = "Uygulama imzası doğrulanamadı. Oyunu resmi kaynaktan yükle."; false }
            !debuggable && Debug.isDebuggerConnected() -> { reason = "Hata ayıklayıcı algılandı."; false }
            else -> true
        }
    }

    @Suppress("DEPRECATION")
    private fun signingSha256(ctx: Context): List<String> {
        val pm = ctx.packageManager
        val certs = if (Build.VERSION.SDK_INT >= 28) {
            val info = pm.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            val si = info.signingInfo ?: return emptyList()
            if (si.hasMultipleSigners()) si.apkContentsSigners else si.signingCertificateHistory
        } else {
            pm.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNATURES).signatures
        } ?: return emptyList()
        val md = MessageDigest.getInstance("SHA-256")
        return certs.map { c -> md.digest(c.toByteArray()).joinToString("") { "%02X".format(it) } }
    }
}
