package com.zenvex.online.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/**
 * Menülerin ortak hareketi. Süreler sonuca göre: basma 0,1 sn, pencere 0,2 sn; çıkış beklemeden kapanır. Dokunma hiçbir
 * zaman kilitlenmez (pencere gelirken de basılabilir). Telefonda "animasyonları kaldır" açıksa Compose süreleri sıfırlar.
 */
object Motion {
    /** ekran görüntüsü testleri ilk kareyi çeker: hareket kapatılır */
    @JvmField var on = true
    private val OUT = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

    /** Tam ekran bölüm: alttan 14 dp kayarak ve belirerek gelir */
    fun Modifier.screenIn(): Modifier = if (!on) this else composed {
        val k = remember { Animatable(0f) }
        LaunchedEffect(Unit) { k.animateTo(1f, tween(200, easing = OUT)) }
        graphicsLayer { alpha = (k.value * 1.6f).coerceAtMost(1f); translationY = (1f - k.value) * 14.dp.toPx() }
    }

    /** Pencere: ortasından büyür, çok az yaylanır */
    fun Modifier.windowIn(): Modifier = if (!on) this else composed {
        val k = remember { Animatable(0f) }
        LaunchedEffect(Unit) { k.animateTo(1f, spring(dampingRatio = 0.78f, stiffness = 700f)) }
        graphicsLayer { val s = 0.92f + 0.08f * k.value; scaleX = s; scaleY = s; alpha = (k.value * 2.2f).coerceIn(0f, 1f) }
    }

    /** Karartma perdesi */
    fun Modifier.scrimIn(): Modifier = if (!on) this else composed {
        val k = remember { Animatable(0f) }
        LaunchedEffect(Unit) { k.animateTo(1f, tween(140)) }
        graphicsLayer { alpha = k.value }
    }

    /** Değeri değişen yuva ([key]: adet ya da eşya): kısa bir büyüme; ilk çizimde hareket yok */
    fun Modifier.bump(key: Any?): Modifier = if (!on) this else composed {
        val k = remember { Animatable(1f) }
        val first = remember { booleanArrayOf(true) }
        LaunchedEffect(key) {
            if (first[0]) { first[0] = false; return@LaunchedEffect }
            k.snapTo(1.16f); k.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 900f))
        }
        graphicsLayer { scaleX = k.value; scaleY = k.value }
    }
}
