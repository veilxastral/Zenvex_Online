package com.zenvex.online.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenvex.online.game.AssetName
import com.zenvex.online.R
import com.zenvex.online.game.Atlas
import com.zenvex.online.game.Audio
import com.zenvex.online.game.GameSession
import com.zenvex.online.game.I18n
import com.zenvex.online.game.Native
import com.zenvex.online.ui.Motion.scrimIn
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.asAndroidBitmap

// =========================================================================== piksel arayüz (lobi + oyun içi)
val PixelFont = FontFamily(Font(R.font.pixel))
/** Piksel yazı tipindeki "fi" bitişik harfi "A" gibi okunuyor ("Profil" → "ProAl"): bitişik harfler kapalı. */
internal const val NO_LIGA = "\"liga\" 0, \"clig\" 0, \"dlig\" 0"

object Px {
    val Panel = Color(0xF02B2B26)
    val PanelDark = Color(0xF0201F1C)
    val Row = Color(0xFF34342E)
    val Edge = Color(0xFF15140F)
    val Text = Color(0xFFE8E4D4)
    val Sub = Color(0xFFA8A48E)
    val Green = Color(0xFF6E8C3A)
    val GreenHi = Color(0xFF86A74A)
    val Blue = Color(0xFF4A6FB5)
    val Red = Color(0xFF8A4A44)
    val Dark = Color(0xFF3A3A33)
    val Name = Color(0xFF45E04F)
    val Level = Color(0xFF9F92FF)
    val Clan = Color(0xFFF6E05A)
    val Orange = Color(0xFFFFB347)
    val Hard = Color(0xFFE8A060)
}

private val TR = java.util.Locale.forLanguageTag("tr-TR")

/**
 * Türkçe "Her Kelimenin İlk Harfi Büyük": yalnız küçük harfle başlayan kelimelerin ilk harfi büyütülür
 * (i → İ doğru çevrilir; XP, Sv, rakamlar ve simgeler olduğu gibi kalır).
 */
fun String.titleTr(): String {
    val sb = StringBuilder(length)
    var start = true
    for (ch in this) {
        if (start && ch.isLetter() && ch.isLowerCase()) sb.append(ch.toString().uppercase(TR)) else sb.append(ch)
        start = ch.isWhitespace() || ch == '(' || ch == '/' || ch == '"' || ch == '·' || ch == '-' || ch == '→'
    }
    return sb.toString()
}

/** Piksel yazı: sert (bulanıksız) gölge. Tek satırlık yazılar (başlık, tuş, etiket) Her Kelime Büyük yazılır. */
@Composable
fun PT(
    text: String,
    size: TextUnit = 16.sp,
    color: Color = Px.Text,
    modifier: Modifier = Modifier,
    align: TextAlign? = null,
    maxLines: Int = 1,
    outline: Boolean = false,
    /** sığmazsa kesmek yerine yazıyı küçült (tuşlar, sekmeler: çevirilerin çoğu Türkçeden uzun) */
    fit: Boolean = false,
    /** çevirme, olduğu gibi yaz (yasal metinler: parça parça çeviri anlamı bozar) */
    raw: Boolean = false,
) {
    val shown = if (raw) text else I18n.show(text, maxLines == 1)
    val style = TextStyle(
        fontFamily = PixelFont, fontFeatureSettings = NO_LIGA, fontSize = size,
        shadow = Shadow(Color(0xE6000000), Offset(if (outline) 3f else 2f, if (outline) 3f else 2f), 0f),
    )
    if (fit) BasicText(
        shown, modifier, style = style.merge(TextStyle(color = color, textAlign = align ?: TextAlign.Unspecified)),
        maxLines = maxLines, overflow = TextOverflow.Ellipsis,
        autoSize = TextAutoSize.StepBased(minFontSize = (size.value * 0.55f).sp, maxFontSize = size, stepSize = 0.5.sp),
    )
    else Text(
        shown, modifier, color = color, textAlign = align, maxLines = maxLines, overflow = TextOverflow.Ellipsis,
        style = style,
    )
}

/** Koyu panel (piksel kenarlı): üstten hafif ışık, kenar içinde ince ışık çizgisi ve alt gölge (kabartma). */
fun Modifier.pxPanel(color: Color = Px.Panel): Modifier = this
    .clip(RoundedCornerShape(3.dp))
    .background(color)
    .pxBevel()
    .border(2.dp, Px.Edge, RoundedCornerShape(3.dp))

/**
 * Kabartma ışığı: üstten aşağı sönen parlaklık, kenarın hemen içinde 1 dp ışık (üst) ve gölge (alt) çizgisi.
 * [raised] false: gömük (ışık altta, gölge üstte) — ray, yuva gibi içe basık yüzeyler için.
 */
fun Modifier.pxBevel(raised: Boolean = true, light: Float = 0.06f): Modifier = drawBehind {
    val e = 2.dp.toPx(); val l = 1.dp.toPx()
    val w = size.width; val h = size.height
    if (raised) {
        drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = light), Color.Transparent), 0f, h * 0.55f), Offset.Zero, Size(w, h * 0.55f))
        drawRect(Color.White.copy(alpha = light * 1.4f), Offset(e, e), Size(w - e * 2, l))
        drawRect(Color.Black.copy(alpha = 0.28f), Offset(e, h - e - l), Size(w - e * 2, l))
    } else {
        drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.30f), Color.Transparent), 0f, h * 0.5f), Offset.Zero, Size(w, h * 0.5f))
        drawRect(Color.White.copy(alpha = light), Offset(e, h - e - l), Size(w - e * 2, l))
    }
}

@Composable
fun PxPanel(modifier: Modifier = Modifier, color: Color = Px.Panel, pad: Dp = 10.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.pxPanel(color).padding(pad), content = content)
}

/**
 * Piksel buton: perçinli metal plaka. Üstte ışık şeridi, altta kalın gölge şeridi (kabartma), köşelerde perçin;
 * basılınca plaka gölge kadar aşağı iner (gömülme), devre dışıyken çapraz çizgili.
 */
@Composable
fun PxButton(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Px.Green,
    icon: String? = null,
    size: TextUnit = 18.sp,
    height: Dp = 44.dp,
    enabled: Boolean = true,
    textColor: Color = Color.White,
    onClick: () -> Unit,
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val sink by animateFloatAsState(if (pressed && enabled) 1f else 0f, spring(0.6f, 1400f), label = "px")
    val c = if (enabled) color else Px.Dark
    // V10 metal tuş görselleri: kızıl (normal / basılı) ve kapalı; diğer renkler kodla çizilir
    val ctx = LocalContext.current
    val art = when {
        !enabled -> remember { UiArt.image(ctx, "btn_off") }
        color == Px.Red -> if (pressed) remember { UiArt.image(ctx, "btn_red_down") } else remember { UiArt.image(ctx, "btn_red") }
        else -> null
    }
    Box(
        modifier.height(height).clip(RoundedCornerShape(3.dp))
            .drawBehind {
                val e = 4.dp.toPx(); val down = e * sink
                val w = this.size.width; val h = this.size.height
                if (art != null) { drawSlice3(art, 0f, 0f, w, h, 32); return@drawBehind }
                // gövde gölgesi (kabartma alt kenarı)
                drawRect(Px.Edge, Offset(0f, 0f), Size(w, h))
                drawRect(Color(c.red * 0.55f, c.green * 0.55f, c.blue * 0.55f, 1f), Offset(2f, down + 2f), Size(w - 4f, h - 4f - down))
                // yüz
                drawRect(c, Offset(2f, down + 2f), Size(w - 4f, h - 4f - e))
                drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.18f), Color.Transparent), down, down + h * 0.6f),
                    Offset(2f, down + 2f), Size(w - 4f, (h - 4f - e) * 0.6f))
                drawRect(Color.White.copy(alpha = 0.3f), Offset(2f, down + 2f), Size(w - 4f, 2.dp.toPx()))
                if (!enabled) {
                    val st = 8.dp.toPx(); var x = -h
                    while (x < w) { drawLine(Color.Black.copy(alpha = 0.18f), Offset(x, h), Offset(x + h, 0f), 2.dp.toPx()); x += st }
                }
                // perçinler
                val rv = 1.6.dp.toPx(); val ins = 5.dp.toPx()
                for ((rx, ry) in listOf(ins to ins + down, w - ins to ins + down, ins to h - e - ins + down, w - ins to h - e - ins + down)) {
                    drawCircle(Color.Black.copy(alpha = 0.45f), rv, Offset(rx + 0.6f, ry + 0.6f))
                    drawCircle(Color.White.copy(alpha = 0.45f), rv, Offset(rx, ry))
                }
            }
            .clickable(interactionSource = src, indication = null) {
                Audio.play("click", bus = Audio.Bus.Ui, pitch = if (enabled) 1f else 0.7f)
                if (enabled) onClick()
            }
            .padding(start = 14.dp, end = 14.dp,
                // görselli tuşların iç plakası ortadan aşağıdadır: yazı süslemenin üstüne binmesin
                top = when { art == null -> (2 + 4 * sink).dp; enabled -> height * 0.22f; else -> height * 0.1f },
                bottom = if (art == null) (6 - 4 * sink).dp else 0.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, (height.value * 0.45f).dp, textColor)
                if (text.isNotEmpty()) Spacer(Modifier.width(10.dp))
            }
            if (text.isNotEmpty()) PT(text, size, if (enabled) textColor else Px.Sub, fit = true)
        }
    }
}

/** Oyun içi kare ikon tuşu (rozetli). */
/** Yalnız simgeli düğmelerin adı (ekran okuyucu için; anahtarlar çeviri dosyalarında var) */
private val ICON_LABELS = mapOf(
    "back" to "Geri", "bag" to "Çanta", "close" to "Kapat", "craft" to "Üret", "crate" to "Koleksiyon", "gear" to "Ayarlar", "info" to "Yenilikler",
    "magic" to "Yetenekler", "mail" to "Posta", "menu" to "Menü", "profile" to "Kahramanlar", "quest" to "Görevler", "trash" to "Sil", "trophy" to "Sıralama",
    "dev" to "Yönetici",
)

@Composable
fun PxIcon(icon: String, modifier: Modifier = Modifier, size: Dp = 48.dp, badge: Int = 0, tint: Color = Px.Text, color: Color = Color(0xCC2B2B26),
           art: String? = null, onClick: () -> Unit) {
    // [art]: Interface/<art>.png varsa simge yerine o çizilir (görsel gelince kod değişmeden kullanılır)
    val hasArt = art != null && UiArt.has(androidx.compose.ui.platform.LocalContext.current, art)
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val sc by animateFloatAsState(if (pressed) 0.9f else 1f, spring(0.5f, 900f), label = "pxi")
    val label = I18n.t(ICON_LABELS[icon] ?: "")
    Box(modifier.scale(sc)) {
        Box(
            Modifier.size(size).semantics { if (label.isNotEmpty()) contentDescription = label; role = Role.Button }
                .clip(RoundedCornerShape(6.dp)).background(color).border(2.dp, Px.Edge, RoundedCornerShape(6.dp))
                .clickable(interactionSource = src, indication = null) { Audio.play("click", bus = Audio.Bus.Ui); onClick() },
            contentAlignment = Alignment.Center,
        ) { if (hasArt) ArtImage(art, Modifier.size(size * 0.86f)) else Icon(icon, size * 0.72f, tint) }
        // posta: kırmızı mühürlü zarf rozeti (V13), sayı üstünde
        if (badge > 0 && icon == "mail") Box(Modifier.align(Alignment.TopEnd).offset(8.dp, (-8).dp).size(24.dp), contentAlignment = Alignment.Center) {
            ArtImage("mail_badge", Modifier.fillMaxSize())
            PT(if (badge > 9) "9+" else "$badge", 10.sp, outline = true, modifier = Modifier.offset(7.dp, 7.dp))
        } else if (badge > 0) Box(
            Modifier.align(Alignment.TopEnd).offset(6.dp, (-6).dp).size(20.dp).clip(CircleShape).background(Color(0xFFE02828))
                .border(1.5.dp, Color.White, CircleShape),
            contentAlignment = Alignment.Center,
        ) { PT(if (badge > 9) "9+" else "$badge", 11.sp) }
    }
}

/** Zombix tarzı iki sekme (Sunucular / Karakter). */
@Composable
fun PxTabs(items: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        items.forEachIndexed { i, s ->
            val on = i == selected
            Box(
                Modifier.weight(1f).height(48.dp)
                    .artBehind(if (on) "tab_on" else "tab_off", slice = 28,
                        fallback = Modifier.background(if (on) Color(0xFF3A372E) else Px.PanelDark).border(1.dp, Px.Edge).drawBehind {
                            if (on) drawRect(Px.Clan, Offset(0f, size.height - 3.dp.toPx()), Size(size.width, 3.dp.toPx()))
                        })
                    .clickable { Audio.play("click", bus = Audio.Bus.Ui); onSelect(i) },
                contentAlignment = Alignment.Center,
            ) { PT(s, 22.sp, if (on) Px.Text else Px.Sub, fit = true) }
        }
    }
}

/** Seviye rozeti (yuvarlak, rakamlı). */
@Composable
fun LevelBadge(level: Int, modifier: Modifier = Modifier, size: Dp = 26.dp) {
    Box(modifier.size(size).clip(CircleShape).background(Color(0xFF26262A)).border(2.dp, Color(0xFFB8B8C8), CircleShape), contentAlignment = Alignment.Center) {
        PT("$level", (size.value * 0.48f).sp)
    }
}

/** Basit piksel çubuk. */
@Composable
fun PxBar(value: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 10.dp) {
    Box(modifier.height(height).background(Color(0xFF15140F)).padding(2.dp)) {
        Box(Modifier.fillMaxWidth(value.coerceIn(0f, 1f)).height(height - 4.dp).background(color)
            .drawBehind { drawRect(Color.White.copy(alpha = 0.25f), Offset.Zero, Size(size.width, size.height * 0.35f)) })
    }
}

// =========================================================================== dünya haritası arka planı
object WorldMapImage {
    /** Harita çözünürlüğü: 1 piksel ≈ 30 dünya pikseli (V8: harita 720 kare; binalar, ağaçlar seçilir) */
    const val SIZE = 1536
    @Volatile private var bmp: Bitmap? = null
    @Volatile private var img: ImageBitmap? = null

    /** Dünyanın piksel haritası (ilk çağrıda Rust'tan üretilir, önbelleklenir; mini harita da bunu kullanır). */
    fun bitmap(): Bitmap? {
        bmp?.let { return it }
        if (GameSession.handle == 0L) return null
        val px = IntArray(SIZE * SIZE)
        synchronized(GameSession.lock) { Native.minimap(GameSession.handle, SIZE, px) }
        val b = Bitmap.createBitmap(px, SIZE, SIZE, Bitmap.Config.ARGB_8888)
        bmp = b
        return b
    }

    fun get(): ImageBitmap? {
        img?.let { return it }
        val b = bitmap()?.asImageBitmap() ?: return null
        img = b
        return b
    }
}


// =========================================================================== tema
object Pal {
    val Bg = Color(0xFF070B14)
    val Panel = Color(0xE6101826)
    val Text = Color(0xFFEEF2F6)
    val Sub = Color(0xFF9AA8BA)
    val Gold = Color(0xFFFFC93C)
    val Red = Color(0xFFFF4D4D)
    val Green = Color(0xFF5BE38A)
    val Blue = Color(0xFF4D9BFF)
    val Purple = Color(0xFFB277FF)
    val Orange = Color(0xFFFF9A3C)
    val Common = Color(0xFFD8DEE6)
    val Rare = Color(0xFF5AA8FF)
    val Epic = Color(0xFFC070FF)
    val Legendary = Color(0xFFFFB030)
    val Seasonal = Color(0xFFFF5A5A)
    fun rarity(r: Int) = when (r) { 1 -> Rare; 2 -> Epic; 3 -> Legendary; 4 -> Seasonal; else -> Common }
}


@Composable
fun T(
    text: String,
    size: TextUnit = 14.sp,
    color: Color = Pal.Text,
    modifier: Modifier = Modifier,
    bold: Boolean = false,
    display: Boolean = false,
    align: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    glow: Color? = null,
) {
    Text(
        I18n.show(text, maxLines == 1), modifier, color = color, textAlign = align, maxLines = maxLines, overflow = TextOverflow.Ellipsis,
        style = TextStyle(
            // tüm arayüz piksel yazı tipiyle (eski cam görünüm kaldırıldı)
            fontFamily = PixelFont, fontFeatureSettings = NO_LIGA, fontSize = size,
            shadow = Shadow(glow ?: Color(0xE6000000), Offset(if (glow != null) 0f else 2f, if (glow != null) 0f else 2f), if (glow != null) 14f else 0f),
        ),
    )
}

// =========================================================================== paneller
/** Eski cam panelin yerine piksel panel: koyu zemin, sert kenar, isteğe bağlı renkli iç çizgi. */
fun Modifier.glass(radius: Dp = 18.dp, accent: Color? = null, alpha: Float = 1f): Modifier = this
    .clip(RoundedCornerShape(3.dp))
    .background(Px.Panel.copy(alpha = Px.Panel.alpha * alpha))
    .pxBevel()
    .border(2.dp, Px.Edge, RoundedCornerShape(3.dp))
    .then(if (accent != null) Modifier.padding(2.dp).border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(2.dp)) else Modifier)

@Composable
fun Panel(modifier: Modifier = Modifier, accent: Color? = null, pad: Dp = 14.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.glass(accent = accent).padding(pad), content = content)
}

// =========================================================================== butonlar
enum class Tone(val top: Color, val bottom: Color, val text: Color, val glow: Color) {
    Gold(Color(0xFFFFE07A), Color(0xFFE8961C), Color(0xFF2A1A04), Color(0xFFFFB030)),
    Blue(Color(0xFF6AB6FF), Color(0xFF2560C8), Color.White, Color(0xFF4D9BFF)),
    Green(Color(0xFF7CF0A0), Color(0xFF1E9A52), Color(0xFF062A14), Color(0xFF5BE38A)),
    Red(Color(0xFFFF7A6A), Color(0xFFC0242C), Color.White, Color(0xFFFF4D4D)),
    Purple(Color(0xFFD0A0FF), Color(0xFF7438D0), Color.White, Color(0xFFB277FF)),
    Dark(Color(0xFF2E3C52), Color(0xFF172232), Color(0xFFDDE6F0), Color(0x00000000)),
}

@Composable
fun GButton(
    text: String,
    modifier: Modifier = Modifier,
    tone: Tone = Tone.Blue,
    icon: String? = null,
    enabled: Boolean = true,
    size: TextUnit = 15.sp,
    height: Dp = 46.dp,
    badge: Int = 0,
    sub: String? = null,
    onClick: () -> Unit,
) {
    // piksel perçinli plaka (PxButton); ton → renk
    val col = when (tone) {
        Tone.Gold -> Color(0xFFB08A2A); Tone.Blue -> Px.Blue; Tone.Green -> Px.Green; Tone.Red -> Px.Red
        Tone.Purple -> Color(0xFF6A4AA0); Tone.Dark -> Px.Dark
    }
    // boyut verilmezse içeriği kadar, verilirse (fillMaxWidth / weight / width) o kadar geniş
    Box(modifier.width(androidx.compose.foundation.layout.IntrinsicSize.Max)) {
        PxButton(if (sub != null) "$text · $sub" else text, Modifier.fillMaxWidth(), col, icon, size, height, enabled, onClick = onClick)
        if (badge > 0) Box(
            Modifier.align(Alignment.TopEnd).offset(6.dp, (-6).dp).size(20.dp).clip(CircleShape).background(Color(0xFFE02828))
                .border(1.5.dp, Color.White, CircleShape),
            contentAlignment = Alignment.Center,
        ) { PT(if (badge > 9) "9+" else "$badge", 10.sp) }
    }
}


// =========================================================================== küçük parçalar
@Composable
fun Chip(icon: String, value: String, color: Color, modifier: Modifier = Modifier, plus: (() -> Unit)? = null) {
    Row(
        modifier.height(34.dp).pxPanel(Px.PanelDark).padding(start = 4.dp, end = if (plus != null) 4.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, 24.dp, color)
        Spacer(Modifier.width(6.dp))
        PT(value, 14.sp, color)
        if (plus != null) {
            Spacer(Modifier.width(8.dp))
            Box(Modifier.size(24.dp).background(Px.Green).border(2.dp, Px.Edge).clickable { plus() }, contentAlignment = Alignment.Center) {
                Icon("plus", 14.dp, Color.White)
            }
        }
    }
}


fun Color.lighten(k: Float) = Color((red * k).coerceAtMost(1f), (green * k).coerceAtMost(1f), (blue * k).coerceAtMost(1f), alpha)

@Composable
fun Tabs(items: List<Pair<String, String>>, selected: Int, modifier: Modifier = Modifier,
         rects: MutableMap<String, androidx.compose.ui.geometry.Rect>? = null, onSelect: (Int) -> Unit) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        items.forEachIndexed { i, (icon, label) ->
            val on = i == selected
            Row(
                (if (rects != null) Modifier.tutRect(rects, "tab$i") else Modifier).clip(RoundedCornerShape(3.dp)).background(if (on) Px.Panel else Px.PanelDark).pxBevel(light = if (on) 0.10f else 0.04f)
                    .drawBehind { if (on) drawRect(Px.Clan, Offset(0f, size.height - 3.dp.toPx()), Size(size.width, 3.dp.toPx())) }
                    .border(2.dp, Px.Edge, RoundedCornerShape(3.dp))
                    .clickable { Audio.play("click", bus = Audio.Bus.Ui); onSelect(i) }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (icon != "dot") { Icon(icon, 18.dp, if (on) Px.Clan else Px.Sub); Spacer(Modifier.width(6.dp)) }
                PT(label, 14.sp, if (on) Px.Text else Px.Sub, fit = true)
            }
        }
    }
}

/** Atlas'tan tek bir görseli Compose resmi olarak verir (önbellekli). */
object SpriteCache {
    private val cache = object : LinkedHashMap<String, ImageBitmap?>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap?>) = size > 220
    }
    fun clear() = synchronized(cache) { cache.clear() }
    fun get(ctx: android.content.Context, key: String): ImageBitmap? = synchronized(cache) {
        if (cache.containsKey(key)) return cache[key]
        // eşya simgesi yoksa aynı adlı dünya nesnesi (ör. kurulabilir tezgâh: s/workbench)
        val b: Bitmap? = runCatching { Atlas.get(ctx).extract(key) }.getOrNull()
            ?: if (key.startsWith("i/")) runCatching { Atlas.get(ctx).extract("s/" + key.removePrefix("i/")) }.getOrNull() else null
        val img = b?.asImageBitmap()
        cache[key] = img
        img
    }
}

@Composable
fun SpriteImage(key: String, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val img = remember(key) { SpriteCache.get(ctx, key) }
    if (img != null) Image(img, null, modifier, filterQuality = FilterQuality.High)
}

/** Eşya kutusu: nadirlik çerçevesi + simge + adet. */
@Composable
fun ItemSlot(id: String?, count: Int = 0, rarity: Int = 0, size: Dp = 64.dp, selected: Boolean = false, label: String? = null, modifier: Modifier = Modifier,
             dur: Int = -1, onClick: (() -> Unit)? = null) {
    // piksel eşya kutusu (PxSlot ile aynı görünüm); dur ≥ 0 → dayanıklılık çubuğu (yüzde)
    val item = id?.let { org.json.JSONObject().put("id", it).put("count", count).put("rarity", rarity).apply { if (dur >= 0) put("dur", dur) } }
    PxSlot(item, size, selected, hint = label,
        modifier = modifier.then(if (onClick != null) Modifier.clickable { Audio.play("click", 0.6f, bus = Audio.Bus.Ui); onClick() } else Modifier))
}

/** Tam ekran karartma + ortada içerik (diyaloglar). */
@Composable
fun Dim(onDismiss: (() -> Unit)? = null, content: @Composable BoxScope.() -> Unit) {
    Box(
        Modifier.fillMaxSize().scrimIn().background(Color(0xB0000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss?.invoke() }
            .imePadding(), // yazı alanı olan pencereler klavyenin üstünde kalsın
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/** Ekran iskeleti: arka plan + başlık + geri. */
@Composable
fun ScreenFrame(title: String, icon: String, onBack: () -> Unit, right: @Composable RowScope.() -> Unit = {}, bg: String? = null,
                content: @Composable ColumnScope.() -> Unit) {
    PxFrame(if (I18n.turkish) title.lowercase(java.util.Locale.forLanguageTag("tr-TR")).titleTr() else I18n.t(title), icon, onBack, right, bg, content)
}


/** Saniye cinsinden sürekli artan zaman (animasyonlar için). */
@Composable
fun rememberTime(): Float {
    var t by remember { mutableStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = System.nanoTime()
        while (true) {
            androidx.compose.runtime.withFrameNanos { now -> t = (now - start) / 1e9f }
        }
    }
    return t
}

// =========================================================================== bildirimler
object Toaster {
    var message by mutableStateOf<String?>(null)
    var good by mutableStateOf(true)
    /** tehlike ya da kayıp: başarı işareti yerine uyarı */
    var alert by mutableStateOf(false)
    var serial by mutableStateOf(0)
    fun show(m: String, ok: Boolean = true) { if (m.isBlank()) return; message = m; good = ok; alert = false; serial++ }
    fun warn(m: String) { show(m); if (m.isNotBlank()) alert = true }
}

/**
 * Bildirim: piksel demir plaka, solda renkli şerit + simge karesi; yukarıdan kayarak gelir, 2,2 sn sonra çekilir.
 * Yeşil başarı, kırmızı hata, turuncu üçgen uyarı; altın/ödül içeren mesajlar altın şeritle.
 */
@Composable
fun BoxScope.ToastHost() {
    val msg = Toaster.message
    val serial = Toaster.serial
    var shown by remember { mutableStateOf<String?>(null) }
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(serial) {
        if (msg != null) { shown = msg; visible = true; delay(2200); visible = false; delay(250); Toaster.message = null }
    }
    val text = shown ?: return
    val reward = Toaster.good && !Toaster.alert && (text.contains("altın") || text.contains("XP") || text.contains("kazandın") || text.contains("eklendi"))
    val accent = when { !Toaster.good -> Color(0xFFE0483C); Toaster.alert -> Px.Orange; reward -> Px.Clan; else -> Px.Name }
    val icon = when { !Toaster.good -> "close"; Toaster.alert -> "alert"; reward -> "coin"; else -> "check" }
    // alt orta, cep/çanta sırasının üstünde: üst orta bölge adı, etkinlik ve duyuru afişlerine ayrıldı (üst üste binmez)
    androidx.compose.animation.AnimatedVisibility(
        visible, Modifier.align(Alignment.BottomCenter).padding(bottom = 124.dp),
        enter = androidx.compose.animation.slideInVertically { it / 2 } + androidx.compose.animation.fadeIn(),
        exit = androidx.compose.animation.slideOutVertically { it / 2 } + androidx.compose.animation.fadeOut(),
    ) { ToastPlate(text, accent, icon) }
}

@Composable
fun ToastPlate(text: String, accent: Color, icon: String) {
    Row(
        Modifier.widthIn(max = 520.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xF21E1D19))
            .border(2.dp, Px.Edge, RoundedCornerShape(3.dp))
            .drawBehind {
                drawRect(accent, Offset.Zero, Size(5.dp.toPx(), size.height))
                drawRect(Color.White.copy(alpha = 0.08f), Offset(5.dp.toPx(), 0f), Size(size.width, 2.dp.toPx()))
                drawRect(Color.Black.copy(alpha = 0.35f), Offset(5.dp.toPx(), size.height - 3.dp.toPx()), Size(size.width, 3.dp.toPx()))
            }
            .padding(start = 14.dp, end = 16.dp, top = 8.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(26.dp).clip(RoundedCornerShape(3.dp)).background(accent.copy(alpha = 0.22f)).border(1.5.dp, accent, RoundedCornerShape(3.dp)),
            contentAlignment = Alignment.Center) { Icon(icon, 16.dp, accent) }
        Spacer(Modifier.width(10.dp))
        PT(if (I18n.turkish) text.titleTr() else I18n.t(text), 15.sp, Px.Text, maxLines = 2)
    }
}


@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Row(modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(6.dp, 16.dp).background(Px.Clan))
        Spacer(Modifier.width(8.dp))
        PT(text, 15.sp, Px.Clan)
    }
}


/**
 * Arayüz görselleri (Interface): amblem, sahne arka planları (lobi, bakım, üretim), HUD tuşları, metal çerçeve.
 * Hepsi gerçek piksel ızgarasında saklanır; ekrana en yakın komşu ile büyütülür (net piksel).
 */
object UiArt {
    private val bmps = ConcurrentHashMap<String, Bitmap>()
    private val imgs = ConcurrentHashMap<String, ImageBitmap>()
    private val missing = ConcurrentHashMap.newKeySet<String>()

    /** Interface/<ad>.png ya da .webp (önbellekli; yoksa null) */
    fun bitmap(ctx: Context, name: String): Bitmap? {
        bmps[name]?.let { return it }
        if (name in missing) return null
        val b = listOf("png", "webp").firstNotNullOfOrNull { ext ->
            runCatching { ctx.assets.open("Interface/${AssetName.of(name)}.$ext").use { BitmapFactory.decodeStream(it) } }.getOrNull()
        }
        if (b == null) { missing += name; return null }
        bmps[name] = b
        return b
    }

    fun has(ctx: Context, name: String): Boolean = bitmap(ctx, name) != null

    /** Kodda geçen adın simge dosyası: Interface/Icon_<ad> ya da Interface/Sign_<ad> */
    private val ICON_FILES = mapOf(
        "magic" to "ic_skill", "skill" to "ic_skill", "gear" to "ic_settings", "settings" to "ic_settings", "user" to "ic_hero", "profile" to "ic_hero",
        "pass" to "ic_pass", "sword" to "ic_attack", "hammer" to "ic_craft", "scroll" to "ic_quest", "volume" to "ic_sound", "shirt" to "ic_wardrobe",
        "hanger" to "ic_wardrobe", "bolt" to "ic_stamina", "car" to "ic_drive", "exit" to "ic_leave", "weapon" to "ic_swap", "hand" to "ic_hand",
    )
    private val drawn = ConcurrentHashMap<String, Bitmap>()

    /** Çizilmiş simge dosyası (yoksa null): yeni çizim klasöre girince koda dokunmadan görünür */
    private fun iconFile(ctx: Context, name: String): Bitmap? = bitmap(ctx, ICON_FILES[name] ?: "ic_$name") ?: bitmap(ctx, "sign_$name")
        ?: if (name == "magic" || name == "skill") bitmap(ctx, "ic_magic") else null

    /**
     * Arayüzün tek simge kapısı. Çizilmiş simge varsa onu, yoksa kod çizimini aynı 24 piksellik ızgaraya, koyu dış çizgiye ve
     * üstten gelen ışığa indirip verir: bütün simgeler aynı elden çıkmış görünür. [tint] verilmezse nesnenin kendi rengi.
     */
    fun icon(ctx: Context, name: String, tint: Color? = null): Bitmap {
        iconFile(ctx, name)?.let { return it }
        return drawn.getOrPut("$name/${tint?.toArgb() ?: 0}") { pixelated(name, tint ?: ICON_COLORS[name] ?: Color(0xFFEDE4CE)) }
    }

    private const val GRID = 24
    private fun pixelated(name: String, c: Color): Bitmap {
        val k = 4; val inner = 22 * k
        val big = ImageBitmap(inner, inner)
        androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(androidx.compose.ui.unit.Density(1f), androidx.compose.ui.unit.LayoutDirection.Ltr,
            androidx.compose.ui.graphics.Canvas(big), Size(inner.toFloat(), inner.toFloat())) { drawIcon(name, c) }
        val src = IntArray(inner * inner); big.asAndroidBitmap().getPixels(src, 0, inner, 0, 0, inner, inner)
        val out = IntArray(GRID * GRID)
        for (y in 0 until 22) for (x in 0 until 22) {
            var a = 0; var r = 0; var g = 0; var b = 0
            for (j in 0 until k) for (i in 0 until k) {
                val p = src[(y * k + j) * inner + x * k + i]; val pa = p ushr 24
                a += pa; r += (p shr 16 and 255) * pa; g += (p shr 8 and 255) * pa; b += (p and 255) * pa
            }
            if (a < 255 * k * k * 2 / 5) continue
            // üstten ışık: ilk üçte bir açık, son üçte bir koyu
            val l = if (y < 7) 1.1f else if (y > 15) 0.8f else 0.95f
            fun q(v: Int) = ((v / a * l).toInt() / 12 * 12).coerceIn(0, 255)
            out[(y + 1) * GRID + x + 1] = (255 shl 24) or (q(r) shl 16) or (q(g) shl 8) or q(b)
        }
        val ink = 0xFF17120D.toInt()
        val edged = out.copyOf()
        for (y in 0 until GRID) for (x in 0 until GRID) if (out[y * GRID + x] == 0 &&
            ((x > 0 && out[y * GRID + x - 1] != 0) || (x < GRID - 1 && out[y * GRID + x + 1] != 0) || (y > 0 && out[(y - 1) * GRID + x] != 0) || (y < GRID - 1 && out[(y + 1) * GRID + x] != 0)))
            edged[y * GRID + x] = ink
        return Bitmap.createBitmap(edged, GRID, GRID, Bitmap.Config.ARGB_8888)
    }

    /** Nesnenin kendi rengi */
    private val ICON_COLORS = mapOf(
        "attack" to 0xFFD8DEE4, "sword" to 0xFFD8DEE4, "weapon" to 0xFFD8DEE4, "reload" to 0xFFE8B84A, "roll" to 0xFF6FD0E8, "craft" to 0xFFD89A4A, "hammer" to 0xFFD89A4A,
        "shop" to 0xFFE8705A, "scroll" to 0xFFEBD9A8, "trophy" to 0xFFFFC94A, "pass" to 0xFFFFC94A, "crown" to 0xFFFFC94A, "star" to 0xFFFFC94A, "bolt" to 0xFFFFD84A,
        "gear" to 0xFFB4BCC4, "settings" to 0xFFB4BCC4, "chat" to 0xFFF0E6CC, "user" to 0xFFE0B48A, "profile" to 0xFFE0B48A, "people" to 0xFFE0B48A,
        "play" to 0xFF8ED65A, "check" to 0xFF8ED65A, "lock" to 0xFFC8A45A, "heart" to 0xFFE8483C, "shield" to 0xFF7AA8D8, "map" to 0xFFD8C088, "wings" to 0xFFE8EEF4,
        "gift" to 0xFFE0605A, "fist" to 0xFFE0B48A, "hand" to 0xFFE0B48A, "wood" to 0xFFB47A44, "refresh" to 0xFF7AC8E8, "trash" to 0xFFB4BCC4, "alert" to 0xFFFFB43A,
        "info" to 0xFF7AC8E8, "flame" to 0xFFFF8A3A, "skull" to 0xFFEDE4CE, "clock" to 0xFFE8D8A8, "calendar" to 0xFFE8705A, "shirt" to 0xFF7AB07A, "exit" to 0xFFE8985A,
        "car" to 0xFFE0A83A, "volume" to 0xFFB4BCC4, "search" to 0xFF9AC8E0, "globe" to 0xFF6AB4E0, "pin" to 0xFFE8483C, "hanger" to 0xFFC8A47A, "paw" to 0xFFC89A6A,
        "mail" to 0xFFF0E0B8, "radio" to 0xFF8EA06A, "dev" to 0xFFE8984A, "ability" to 0xFFFFC94A, "fish" to 0xFF7AC0D8, "root" to 0xFFB48A5A,
    ).mapValues { Color(it.value) }

    fun image(ctx: Context, name: String): ImageBitmap? {
        imgs[name]?.let { return it }
        val i = bitmap(ctx, name)?.asImageBitmap() ?: return null
        imgs[name] = i
        return i
    }
}

/** Piksel görsel (en yakın komşu, oran korunur, ortalanır). */
@Composable
fun ArtImage(name: String, modifier: Modifier, silhouette: Boolean = false) {
    val ctx = LocalContext.current
    val img = remember(name) { UiArt.image(ctx, name) } ?: return
    Canvas(modifier) {
        val k = minOf(size.width / img.width, size.height / img.height)
        val w = img.width * k; val h = img.height * k
        drawImage(img, IntOffset.Zero, IntSize(img.width, img.height), IntOffset(((size.width - w) / 2).toInt(), ((size.height - h) / 2).toInt()),
            IntSize(w.toInt(), h.toInt()), filterQuality = FilterQuality.None,
            colorFilter = if (silhouette) androidx.compose.ui.graphics.ColorFilter.tint(androidx.compose.ui.graphics.Color(0xFF0A0908)) else null)
    }
}


/**
 * Sahne arka planı: ekranı kaplar, yavaşça kayar ve hafif yakınlaşır (Ken Burns); [dim] kadar karartılır.
 * [t] saniye cinsinden zaman (rememberTime); null ise sabit durur.
 */
@Composable
fun SceneBackground(
    name: String, t: Float?, modifier: Modifier = Modifier.fillMaxSize(), dim: Float = 0.2f,
    zoom: Float = 1.06f, ax: Float = 0.5f, ay: Float = 0.5f, drift: Float = 0.45f,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val ctx = LocalContext.current
    val img = remember(name) { UiArt.image(ctx, name) }
    Box(modifier.then(Modifier.fillMaxSize())) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(Color(0xFF15120F))
            if (img != null) {
                val z = zoom + (if (t != null) 0.04f * sin(t * 0.05f) else 0f)
                val k = maxOf(size.width / img.width, size.height / img.height) * z
                val w = img.width * k; val h = img.height * k
                // [ax, ay] kadraj merkezi (0 sol/üst, 1 sağ/alt), [drift] gezinme genliği
                val px = (ax + (if (t != null) drift * sin(t * 0.031f) else 0f)).coerceIn(0f, 1f)
                val py = (ay + (if (t != null) drift * 0.9f * sin(t * 0.023f + 1.1f) else 0f)).coerceIn(0f, 1f)
                drawImage(img, IntOffset.Zero, IntSize(img.width, img.height),
                    IntOffset(((size.width - w) * px).toInt(), ((size.height - h) * py).toInt()), IntSize(w.toInt(), h.toInt()),
                    filterQuality = FilterQuality.None)
            }
            if (dim > 0f) drawRect(Color.Black.copy(alpha = dim))
        }
        content()
    }
}

/**
 * Perçinli metal çerçeve (Interface/frame.png) dokuz parçalı çizim: köşeler hiç esnemez, kenarlar tek eksende,
 * orta panel iki eksende esner. 1 kaynak piksel = [px] dp. İçerik için en az ~22 dp iç boşluk bırakılmalı.
 */
@Composable
fun Modifier.metalFrame(px: Dp = 1.6.dp, name: String = "frame", corner: Int = 18): Modifier {
    val ctx = LocalContext.current
    val img = remember(name) { UiArt.image(ctx, name) } ?: return this.pxPanel(Px.Panel)
    return this.drawBehind {
        val k = px.toPx()
        val c = corner // köşe kaynak boyu
        val sw = img.width; val sh = img.height
        val dc = (c * k).toInt()
        val W = size.width.toInt(); val H = size.height.toInt()
        fun part(sx: Int, sy: Int, sw2: Int, sh2: Int, dx: Int, dy: Int, dw: Int, dh: Int) {
            if (dw > 0 && dh > 0) drawImage(img, IntOffset(sx, sy), IntSize(sw2, sh2), IntOffset(dx, dy), IntSize(dw, dh), filterQuality = FilterQuality.None)
        }
        val mw = sw - 2 * c; val mh = sh - 2 * c
        part(c, c, mw, mh, dc, dc, W - 2 * dc, H - 2 * dc)               // orta
        part(c, 0, mw, c, dc, 0, W - 2 * dc, dc)                         // üst
        part(c, sh - c, mw, c, dc, H - dc, W - 2 * dc, dc)               // alt
        part(0, c, c, mh, 0, dc, dc, H - 2 * dc)                         // sol
        part(sw - c, c, c, mh, W - dc, dc, dc, H - 2 * dc)               // sağ
        part(0, 0, c, c, 0, 0, dc, dc)
        part(sw - c, 0, c, c, W - dc, 0, dc, dc)
        part(0, sh - c, c, c, 0, H - dc, dc, dc)
        part(sw - c, sh - c, c, c, W - dc, H - dc, dc, dc)
    }
}

/** Görseli kutuya çizer (DrawScope içinde): [fill] doğruysa tam kaplar, değilse oranı koruyup ortalar. */
fun androidx.compose.ui.graphics.drawscope.DrawScope.drawArt(img: ImageBitmap, x: Float, y: Float, w: Float, h: Float, alpha: Float = 1f,
                                                            fq: FilterQuality = FilterQuality.None) {
    if (w <= 0f || h <= 0f) return
    drawImage(img, IntOffset.Zero, IntSize(img.width, img.height), IntOffset(x.toInt(), y.toInt()), IntSize(w.toInt(), h.toInt()),
        alpha = alpha, filterQuality = fq)
}

/**
 * Yatay üç parçalı çizim (V10 tuş, sekme, unvan şeridi): uçlar ([capL]/[capR] kaynak px) oranı koruyarak yüksekliğe
 * göre ölçeklenir, orta kısım yatayda esner.
 */
fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSlice3(img: ImageBitmap, x: Float, y: Float, w: Float, h: Float, capL: Int, capR: Int = capL,
                                                               alpha: Float = 1f) {
    val k = h / img.height
    // dar kutuda uçlar daralır (her biri en çok genişliğin %40'ı), orta şerit kalır
    val f = minOf(1f, w * 0.8f / ((capL + capR) * k))
    val l = capL * k * f; val r = capR * k * f
    fun part(sx: Int, sw: Int, dx: Float, dw: Float) {
        if (sw > 0 && dw > 0f) drawImage(img, IntOffset(sx, 0), IntSize(sw, img.height), IntOffset(dx.toInt(), y.toInt()),
            IntSize((dx + dw).toInt() - dx.toInt(), h.toInt()), alpha = alpha, filterQuality = FilterQuality.None)
    }
    part(0, capL, x, l)
    part(capL, img.width - capL - capR, x + l, w - l - r)
    part(img.width - capR, capR, x + w - r, r)
}

/** Arayüz görseliyle zemin: yoksa [fallback] (null ise hiçbir şey) */
@Composable
fun Modifier.artBehind(name: String, slice: Int = 0, alpha: Float = 1f, fallback: Modifier? = null): Modifier {
    val ctx = LocalContext.current
    val img = remember(name) { UiArt.image(ctx, name) } ?: return if (fallback != null) this.then(fallback) else this
    return this.drawBehind {
        if (slice > 0) drawSlice3(img, 0f, 0f, size.width, size.height, slice, alpha = alpha)
        else drawArt(img, 0f, 0f, size.width, size.height, alpha, FilterQuality.Low)
    }
}

/** Kapat tuşu: V10 çarpı görseli (yoksa ikonlu kare tuş). */
@Composable
fun CloseButton(size: Dp = 36.dp, onClick: () -> Unit) {
    val ctx = LocalContext.current
    if (remember { UiArt.image(ctx, "btn_close") } == null) { PxIcon("close", size = size, onClick = onClick); return }
    val label = com.zenvex.online.game.I18n.t("Kapat")
    ArtImage("btn_close", Modifier.size(size).semantics { contentDescription = label; role = Role.Button }.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
        com.zenvex.online.game.Audio.play("click", bus = com.zenvex.online.game.Audio.Bus.Ui); onClick()
    })
}

/** Görseli kutuyu kaplayacak şekilde ortadan kırparak zemine çizer ([dim] kadar karartır). Yoksa değişiklik yok. */
@Composable
fun Modifier.artCover(name: String, dim: Float = 0f, ay: Float = 0.5f): Modifier {
    val ctx = LocalContext.current
    val img = remember(name) { UiArt.image(ctx, name) } ?: return this
    return this.drawBehind {
        val k = maxOf(size.width / img.width, size.height / img.height)
        val sw = (size.width / k).toInt().coerceAtMost(img.width); val sh = (size.height / k).toInt().coerceAtMost(img.height)
        val sx = (img.width - sw) / 2; val sy = ((img.height - sh) * ay).toInt()
        drawImage(img, IntOffset(sx, sy), IntSize(sw, sh), IntOffset.Zero, IntSize(size.width.toInt(), size.height.toInt()),
            filterQuality = FilterQuality.None)
        if (dim > 0f) drawRect(Color.Black.copy(alpha = dim))
    }
}

/**
 * Menülerin ortak hareketi. Süreler sonuca göre: basma 0,1 sn, pencere 0,2 sn; çıkış beklemeden kapanır. Dokunma hiçbir
 * zaman kilitlenmez (pencere gelirken de basılabilir). Telefonda "animasyonları kaldır" açıksa Compose süreleri sıfırlar.
 */
object Motion {
    private val OUT = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
    private val calm get() = com.zenvex.online.game.Settings.current.reduceMotion

    /** son dokunulan yer (pencere pikseli): pencere, onu açan tuştan büyüyerek çıkar */
    private var touch = Offset.Unspecified
    fun Modifier.rememberTouch(): Modifier = pointerInput(Unit) {
        awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.changedToDownIgnoreConsumed() }?.let { touch = it.position } }
    }

    /** Aynı raftaki pencereye geçiş: yer değişmediği için yalnız kısa bir belirme */
    fun sibling() { touch = Offset.Unspecified }

    /** Açan tuştan çıkıp yerine oturma: [from] başlangıç büyüklüğü */
    private fun Modifier.growFrom(k: Float, from: Float): Modifier = composed {
        val start = remember { touch }
        var origin by remember { mutableStateOf(TransformOrigin.Center) }
        onPlaced { c ->
            if (start.isSpecified) {
                val at = c.positionInRoot()
                origin = TransformOrigin((start.x - at.x) / c.size.width.coerceAtLeast(1), (start.y - at.y) / c.size.height.coerceAtLeast(1))
            }
        }.graphicsLayer { val low = if (start.isSpecified) from else 0.98f; val s = low + (1f - low) * k; scaleX = s; scaleY = s; transformOrigin = origin; alpha = (k * 2.2f).coerceIn(0f, 1f) }
    }

    /** Tam ekran bölüm: onu açan tuştan büyüyerek gelir */
    fun Modifier.screenIn(): Modifier = composed {
        val k = remember { Animatable(0f) }
        LaunchedEffect(Unit) { k.animateTo(1f, tween(260, easing = OUT)) }
        if (calm) graphicsLayer { alpha = k.value } else growFrom(k.value, 0.80f)
    }

    /** Pencere: onu açan tuştan çıkar */
    fun Modifier.windowIn(): Modifier = composed {
        val k = remember { Animatable(0f) }
        // sönümü 1: kendiliğinden açılan pencere sallanmaz
        LaunchedEffect(Unit) { k.animateTo(1f, spring(dampingRatio = 1f, stiffness = 420f)) }
        if (calm) graphicsLayer { alpha = k.value.coerceIn(0f, 1f) } else growFrom(k.value, 0.55f)
    }

    /** Karartma perdesi */
    fun Modifier.scrimIn(): Modifier = composed {
        val k = remember { Animatable(0f) }
        LaunchedEffect(Unit) { k.animateTo(1f, tween(140)) }
        graphicsLayer { alpha = k.value }
    }

    /** Değeri değişen yuva ([key]: adet ya da eşya): kısa bir büyüme; ilk çizimde hareket yok */
    fun Modifier.bump(key: Any?): Modifier = composed {
        val k = remember { Animatable(1f) }
        val first = remember { booleanArrayOf(true) }
        LaunchedEffect(key) {
            if (first[0]) { first[0] = false; return@LaunchedEffect }
            k.snapTo(1.16f); k.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 900f))
        }
        graphicsLayer { scaleX = k.value; scaleY = k.value }
    }
}

/** V11 piksel simgeleri (Interface/ic_<ad>.png): varsa vektörün yerine çizilir, renklendirilmez. */
/** Arayüz simgesi: tam kat büyütülmeye yakın, en yakın komşuyla çizilir ([UiArt.icon]). [tint] verilirse tek renk (kapalı, seçili, tehlike). */
@Composable
fun Icon(name: String, size: Dp, tint: Color = Pal.Text, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    // yazı renkleri simgeye kendi rengini verir, başka renk bilerek seçilmiştir
    val own = tint == Pal.Text || tint == Px.Text || tint == Color.White
    val img = remember(name, tint) { UiArt.icon(ctx, name, if (own) null else tint.copy(alpha = 1f)).asImageBitmap() }
    Canvas(modifier.size(size)) {
        val k = minOf(this.size.width / img.width, this.size.height / img.height)
        val w = img.width * k; val h = img.height * k
        drawImage(img, IntOffset.Zero, IntSize(img.width, img.height), IntOffset(((this.size.width - w) / 2).toInt(), ((this.size.height - h) / 2).toInt()),
            IntSize(w.toInt(), h.toInt()), alpha = tint.alpha, filterQuality = FilterQuality.None)
    }
}

private fun DrawScope.p(x: Float, y: Float) = Offset(x * size.width, y * size.height)

fun DrawScope.drawIcon(name: String, c: Color) {
    val w = size.width
    val st = Stroke(w * 0.1f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val thin = Stroke(w * 0.07f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun path(vararg pts: Float, close: Boolean = true): Path = Path().apply {
        moveTo(pts[0] * w, pts[1] * w)
        var i = 2
        while (i < pts.size) { lineTo(pts[i] * w, pts[i + 1] * w); i += 2 }
        if (close) close()
    }
    when (name) {
        "back" -> drawPath(path(0.62f, 0.2f, 0.32f, 0.5f, 0.62f, 0.8f, close = false), c, style = st)
        "next" -> drawPath(path(0.38f, 0.2f, 0.68f, 0.5f, 0.38f, 0.8f, close = false), c, style = st)
        "plus" -> { drawLine(c, p(0.5f, 0.2f), p(0.5f, 0.8f), w * 0.14f, StrokeCap.Round); drawLine(c, p(0.2f, 0.5f), p(0.8f, 0.5f), w * 0.14f, StrokeCap.Round) }
        "minus" -> drawLine(c, p(0.2f, 0.5f), p(0.8f, 0.5f), w * 0.14f, StrokeCap.Round)
        "check" -> drawPath(path(0.2f, 0.52f, 0.42f, 0.74f, 0.82f, 0.28f, close = false), c, style = st)
        "close" -> { drawLine(c, p(0.25f, 0.25f), p(0.75f, 0.75f), w * 0.12f, StrokeCap.Round); drawLine(c, p(0.75f, 0.25f), p(0.25f, 0.75f), w * 0.12f, StrokeCap.Round) }
        "coin" -> {
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF2A8), Color(0xFFFFC23A), Color(0xFFB87A0C)), center = p(0.4f, 0.35f), radius = w * 0.55f), w * 0.42f)
            drawCircle(Color(0xFF8A5A08), w * 0.3f, style = Stroke(w * 0.05f))
            drawPath(path(0.5f, 0.3f, 0.56f, 0.45f, 0.7f, 0.46f, 0.59f, 0.56f, 0.63f, 0.71f, 0.5f, 0.62f, 0.37f, 0.71f, 0.41f, 0.56f, 0.3f, 0.46f, 0.44f, 0.45f), Color(0xFFFFF4C0))
        }
        "gem" -> {
            val g = path(0.5f, 0.88f, 0.1f, 0.38f, 0.28f, 0.14f, 0.72f, 0.14f, 0.9f, 0.38f)
            drawPath(g, Brush.linearGradient(listOf(Color(0xFFB8F4FF), Color(0xFF2AA8E8), Color(0xFF1A5AB0)), p(0.2f, 0.1f), p(0.8f, 0.9f)))
            drawPath(path(0.1f, 0.38f, 0.9f, 0.38f, close = false), Color.White.copy(alpha = 0.6f), style = thin)
            drawPath(path(0.35f, 0.38f, 0.5f, 0.88f, 0.65f, 0.38f, close = false), Color.White.copy(alpha = 0.35f), style = thin)
        }
        "star" -> star(c, 0.5f, 0.52f, 0.42f, 0.18f)
        "sword", "attack" -> {
            drawLine(c, p(0.22f, 0.78f), p(0.8f, 0.2f), w * 0.11f, StrokeCap.Round)
            drawLine(c, p(0.18f, 0.55f), p(0.45f, 0.82f), w * 0.11f, StrokeCap.Round)
            drawLine(c, p(0.12f, 0.88f), p(0.25f, 0.75f), w * 0.13f, StrokeCap.Round)
        }
        "bag" -> { // sırt çantası: kapak, ön cep, askılar
            drawRoundRect(c, p(0.2f, 0.22f), Size(w * 0.6f, w * 0.68f), CornerRadius(w * 0.16f))
            drawRoundRect(Color.Black.copy(alpha = 0.28f), p(0.2f, 0.22f), Size(w * 0.6f, w * 0.24f), CornerRadius(w * 0.16f))
            drawRoundRect(Color.Black.copy(alpha = 0.3f), p(0.3f, 0.56f), Size(w * 0.4f, w * 0.24f), CornerRadius(w * 0.06f))
            drawLine(c.copy(alpha = 0.9f), p(0.36f, 0.6f), p(0.64f, 0.6f), w * 0.05f)
            drawArc(c, 180f, 180f, false, p(0.36f, 0.08f), Size(w * 0.28f, w * 0.26f), style = thin)
            drawRect(Color.Black.copy(alpha = 0.45f), p(0.46f, 0.4f), Size(w * 0.08f, w * 0.1f))
        }
        "craft", "hammer" -> {
            drawLine(c, p(0.25f, 0.82f), p(0.6f, 0.42f), w * 0.11f, StrokeCap.Round)
            rotate(45f, p(0.6f, 0.36f)) { drawRoundRect(c, p(0.38f, 0.26f), Size(w * 0.46f, w * 0.2f), CornerRadius(w * 0.05f)) }
        }
        "shop" -> {
            drawPath(path(0.12f, 0.4f, 0.88f, 0.4f, 0.8f, 0.86f, 0.2f, 0.86f), c)
            drawArc(c, 180f, 180f, false, p(0.3f, 0.14f), Size(w * 0.4f, w * 0.48f), style = st)
        }
        "quest", "scroll" -> {
            drawRoundRect(c, p(0.22f, 0.14f), Size(w * 0.56f, w * 0.72f), CornerRadius(w * 0.08f), style = st)
            for (k in 0..2) drawLine(c, p(0.34f, 0.34f + k * 0.16f), p(0.66f, 0.34f + k * 0.16f), w * 0.07f, StrokeCap.Round)
        }
        "trophy", "pass" -> {
            drawPath(path(0.26f, 0.14f, 0.74f, 0.14f, 0.7f, 0.42f, 0.5f, 0.58f, 0.3f, 0.42f), c)
            drawArc(c, 90f, 180f, false, p(0.1f, 0.18f), Size(w * 0.3f, w * 0.26f), style = thin)
            drawArc(c, 270f, 180f, false, p(0.6f, 0.18f), Size(w * 0.3f, w * 0.26f), style = thin)
            drawRect(c, p(0.44f, 0.56f), Size(w * 0.12f, w * 0.16f))
            drawRoundRect(c, p(0.28f, 0.72f), Size(w * 0.44f, w * 0.12f), CornerRadius(w * 0.04f))
        }
        "gear", "settings" -> {
            for (k in 0 until 8) rotate(k * 45f) { drawRoundRect(c, p(0.43f, 0.06f), Size(w * 0.14f, w * 0.2f), CornerRadius(w * 0.03f)) }
            drawCircle(c, w * 0.3f)
            drawCircle(Color.Black.copy(alpha = 0.55f), w * 0.12f)
        }
        "chat" -> {
            drawRoundRect(c, p(0.1f, 0.16f), Size(w * 0.8f, w * 0.54f), CornerRadius(w * 0.18f))
            drawPath(path(0.28f, 0.6f, 0.22f, 0.88f, 0.48f, 0.66f), c)
            for (k in 0..2) drawCircle(Color.Black.copy(alpha = 0.45f), w * 0.05f, p(0.32f + k * 0.18f, 0.43f))
        }
        "user", "profile" -> { drawCircle(c, w * 0.18f, p(0.5f, 0.32f)); drawArc(c, 180f, 180f, true, p(0.16f, 0.54f), Size(w * 0.68f, w * 0.64f)) }
        "people" -> {
            drawCircle(c.copy(alpha = 0.6f), w * 0.13f, p(0.68f, 0.32f)); drawArc(c.copy(alpha = 0.6f), 180f, 180f, true, p(0.46f, 0.5f), Size(w * 0.46f, w * 0.48f))
            drawCircle(c, w * 0.15f, p(0.38f, 0.36f)); drawArc(c, 180f, 180f, true, p(0.1f, 0.56f), Size(w * 0.56f, w * 0.52f))
        }
        "play" -> drawPath(path(0.3f, 0.16f, 0.84f, 0.5f, 0.3f, 0.84f), c)
        "lock" -> {
            drawArc(c, 180f, 180f, false, p(0.3f, 0.14f), Size(w * 0.4f, w * 0.44f), style = st)
            drawRoundRect(c, p(0.2f, 0.4f), Size(w * 0.6f, w * 0.46f), CornerRadius(w * 0.08f))
        }
        "heart" -> {
            val h = Path().apply {
                moveTo(0.5f * w, 0.85f * w)
                cubicTo(0.05f * w, 0.55f * w, 0.1f * w, 0.12f * w, 0.5f * w, 0.3f * w)
                cubicTo(0.9f * w, 0.12f * w, 0.95f * w, 0.55f * w, 0.5f * w, 0.85f * w)
                close()
            }
            drawPath(h, c)
        }
        "shield" -> {
            val s = Path().apply {
                moveTo(0.5f * w, 0.1f * w); lineTo(0.84f * w, 0.22f * w)
                cubicTo(0.84f * w, 0.6f * w, 0.7f * w, 0.78f * w, 0.5f * w, 0.9f * w)
                cubicTo(0.3f * w, 0.78f * w, 0.16f * w, 0.6f * w, 0.16f * w, 0.22f * w); close()
            }
            drawPath(s, c)
            drawPath(path(0.5f, 0.2f, 0.5f, 0.8f, close = false), Color.Black.copy(alpha = 0.25f), style = thin)
        }
        "bolt" -> drawPath(path(0.58f, 0.08f, 0.22f, 0.56f, 0.46f, 0.56f, 0.38f, 0.92f, 0.78f, 0.42f, 0.54f, 0.42f), c)
        "map" -> drawPath(path(0.1f, 0.22f, 0.36f, 0.12f, 0.64f, 0.22f, 0.9f, 0.12f, 0.9f, 0.78f, 0.64f, 0.88f, 0.36f, 0.78f, 0.1f, 0.88f), c, style = thin)
        "wings" -> {
            // iki kanat: kökte birleşen, dışa doğru üç tüy basamaklı
            drawPath(path(0.48f, 0.42f, 0.30f, 0.22f, 0.04f, 0.18f, 0.12f, 0.34f, 0.04f, 0.42f, 0.16f, 0.54f, 0.10f, 0.64f, 0.30f, 0.66f, 0.48f, 0.58f), c)
            drawPath(path(0.52f, 0.42f, 0.70f, 0.22f, 0.96f, 0.18f, 0.88f, 0.34f, 0.96f, 0.42f, 0.84f, 0.54f, 0.90f, 0.64f, 0.70f, 0.66f, 0.52f, 0.58f), c)
            drawCircle(c, w * 0.07f, p(0.5f, 0.5f))
        }
        "crown" -> drawPath(path(0.12f, 0.76f, 0.1f, 0.3f, 0.32f, 0.5f, 0.5f, 0.2f, 0.68f, 0.5f, 0.9f, 0.3f, 0.88f, 0.76f), c)
        "gift" -> {
            drawRoundRect(c, p(0.14f, 0.4f), Size(w * 0.72f, w * 0.48f), CornerRadius(w * 0.06f))
            drawRoundRect(c, p(0.1f, 0.28f), Size(w * 0.8f, w * 0.16f), CornerRadius(w * 0.05f))
            drawRect(Color.Black.copy(alpha = 0.35f), p(0.45f, 0.28f), Size(w * 0.1f, w * 0.6f))
            drawCircle(c, w * 0.1f, p(0.38f, 0.2f), style = thin); drawCircle(c, w * 0.1f, p(0.62f, 0.2f), style = thin)
        }
        "fist" -> {
            drawRoundRect(c, p(0.2f, 0.3f), Size(w * 0.56f, w * 0.5f), CornerRadius(w * 0.16f))
            for (k in 0..3) drawLine(Color.Black.copy(alpha = 0.35f), p(0.3f + k * 0.13f, 0.32f), p(0.3f + k * 0.13f, 0.5f), w * 0.04f)
            drawRoundRect(c, p(0.62f, 0.45f), Size(w * 0.22f, w * 0.18f), CornerRadius(w * 0.08f))
        }
        "magic", "skill" -> {
            star(c, 0.38f, 0.45f, 0.3f, 0.12f)
            star(c.copy(alpha = 0.7f), 0.74f, 0.72f, 0.16f, 0.06f)
            star(c.copy(alpha = 0.7f), 0.76f, 0.22f, 0.12f, 0.05f)
        }
        "wood" -> {
            drawRoundRect(Color(0xFFA0703E), p(0.12f, 0.36f), Size(w * 0.76f, w * 0.32f), CornerRadius(w * 0.16f))
            drawCircle(Color(0xFFE0B880), w * 0.15f, p(0.74f, 0.52f)); drawCircle(Color(0xFFA0703E), w * 0.08f, p(0.74f, 0.52f), style = thin)
        }
        "refresh" -> {
            drawArc(c, 30f, 290f, false, p(0.2f, 0.2f), Size(w * 0.6f, w * 0.6f), style = st)
            drawPath(path(0.72f, 0.12f, 0.86f, 0.42f, 0.56f, 0.38f), c)
        }
        "trash" -> {
            drawRoundRect(c, p(0.24f, 0.3f), Size(w * 0.52f, w * 0.58f), CornerRadius(w * 0.06f))
            drawLine(c, p(0.16f, 0.24f), p(0.84f, 0.24f), w * 0.09f, StrokeCap.Round)
            drawLine(c, p(0.4f, 0.14f), p(0.6f, 0.14f), w * 0.09f, StrokeCap.Round)
        }
        "alert" -> {
            drawPath(path(0.5f, 0.1f, 0.94f, 0.88f, 0.06f, 0.88f), c)
            drawLine(Color(0xFF1E1D19), p(0.5f, 0.38f), p(0.5f, 0.6f), w * 0.1f, StrokeCap.Round); drawCircle(Color(0xFF1E1D19), w * 0.06f, p(0.5f, 0.75f))
        }
        "info" -> { drawCircle(c, w * 0.42f, style = thin); drawLine(c, p(0.5f, 0.45f), p(0.5f, 0.72f), w * 0.1f, StrokeCap.Round); drawCircle(c, w * 0.06f, p(0.5f, 0.3f)) }
        "respawn" -> {
            // yeniden doğuş: yeşil dönüş oku içinde parlayan kalp ve kıvılcım (renkli, boyanmaz)
            val ring = Brush.sweepGradient(listOf(Color(0xFF3CE08A), Color(0xFFB8FFD8), Color(0xFF2AB86A), Color(0xFF3CE08A)), p(0.5f, 0.5f))
            drawArc(ring, 40f, 280f, false, p(0.1f, 0.1f), Size(w * 0.8f, w * 0.8f), style = Stroke(w * 0.085f, cap = StrokeCap.Round))
            drawPath(path(0.82f, 0.05f, 0.95f, 0.30f, 0.66f, 0.30f), Color(0xFFB8FFD8))
            val heart = Path().apply {
                moveTo(0.5f * w, 0.74f * w)
                cubicTo(0.2f * w, 0.54f * w, 0.28f * w, 0.28f * w, 0.5f * w, 0.42f * w)
                cubicTo(0.72f * w, 0.28f * w, 0.8f * w, 0.54f * w, 0.5f * w, 0.74f * w); close()
            }
            drawPath(heart, Brush.verticalGradient(listOf(Color(0xFFFF8A8A), Color(0xFFD02030)), 0.3f * w, 0.75f * w))
            drawPath(heart, Color(0xFF3A0810), style = Stroke(w * 0.035f, join = StrokeJoin.Round))
            drawCircle(Color.White.copy(alpha = 0.75f), w * 0.04f, p(0.38f, 0.45f))
            star(Color(0xFFFFF4B0), 0.2f, 0.2f, 0.11f, 0.04f)
        }
        "flame" -> {
            val f = Path().apply {
                moveTo(0.5f * w, 0.08f * w)
                cubicTo(0.9f * w, 0.4f * w, 0.85f * w, 0.9f * w, 0.5f * w, 0.92f * w)
                cubicTo(0.15f * w, 0.9f * w, 0.1f * w, 0.5f * w, 0.36f * w, 0.36f * w)
                cubicTo(0.38f * w, 0.5f * w, 0.48f * w, 0.52f * w, 0.5f * w, 0.08f * w); close()
            }
            drawPath(f, Brush.verticalGradient(listOf(Color(0xFFFFE070), Color(0xFFFF5A20)), 0f, w))
        }
        "skull" -> {
            drawCircle(c, w * 0.32f, p(0.5f, 0.42f))
            drawRoundRect(c, p(0.32f, 0.56f), Size(w * 0.36f, w * 0.3f), CornerRadius(w * 0.06f))
            drawCircle(Color.Black.copy(alpha = 0.7f), w * 0.09f, p(0.38f, 0.44f)); drawCircle(Color.Black.copy(alpha = 0.7f), w * 0.09f, p(0.62f, 0.44f))
        }
        "clock" -> {
            drawCircle(c, w * 0.36f, p(0.5f, 0.5f), style = thin)
            drawLine(c, p(0.5f, 0.5f), p(0.5f, 0.28f), w * 0.08f, StrokeCap.Round)
            drawLine(c, p(0.5f, 0.5f), p(0.66f, 0.58f), w * 0.08f, StrokeCap.Round)
        }
        "calendar" -> {
            drawRoundRect(c, p(0.14f, 0.2f), Size(w * 0.72f, w * 0.66f), CornerRadius(w * 0.1f), style = thin)
            drawRect(c, p(0.14f, 0.2f), Size(w * 0.72f, w * 0.16f))
            for (k in 0..2) for (j in 0..1) drawCircle(c, w * 0.05f, p(0.3f + k * 0.2f, 0.52f + j * 0.18f))
        }
        "shirt" -> drawPath(path(0.32f, 0.14f, 0.12f, 0.28f, 0.22f, 0.46f, 0.3f, 0.42f, 0.3f, 0.88f, 0.7f, 0.88f, 0.7f, 0.42f, 0.78f, 0.46f, 0.88f, 0.28f, 0.68f, 0.14f, 0.5f, 0.24f), c)
        "menu" -> for (k in 0..2) drawLine(c, p(0.2f, 0.3f + k * 0.2f), p(0.8f, 0.3f + k * 0.2f), w * 0.1f, StrokeCap.Round)
        "exit" -> {
            drawRoundRect(c, p(0.16f, 0.14f), Size(w * 0.42f, w * 0.72f), CornerRadius(w * 0.06f), style = thin)
            drawLine(c, p(0.42f, 0.5f), p(0.88f, 0.5f), w * 0.09f, StrokeCap.Round)
            drawPath(path(0.72f, 0.34f, 0.88f, 0.5f, 0.72f, 0.66f, close = false), c, style = thin)
        }
        "car" -> {
            drawRoundRect(c, p(0.08f, 0.44f), Size(w * 0.84f, w * 0.26f), CornerRadius(w * 0.1f))
            drawPath(path(0.24f, 0.46f, 0.34f, 0.24f, 0.66f, 0.24f, 0.78f, 0.46f), c)
            drawCircle(Color.Black.copy(alpha = 0.8f), w * 0.1f, p(0.28f, 0.72f)); drawCircle(Color.Black.copy(alpha = 0.8f), w * 0.1f, p(0.72f, 0.72f))
        }
        "volume" -> {
            drawPath(path(0.12f, 0.38f, 0.3f, 0.38f, 0.52f, 0.18f, 0.52f, 0.82f, 0.3f, 0.62f, 0.12f, 0.62f), c)
            drawArc(c, -45f, 90f, false, p(0.46f, 0.3f), Size(w * 0.32f, w * 0.4f), style = thin)
        }
        "search" -> {
            drawCircle(c, w * 0.26f, p(0.42f, 0.42f), style = thin)
            drawLine(c, p(0.61f, 0.61f), p(0.88f, 0.88f), w * 0.12f, StrokeCap.Round)
        }
        "eye" -> {
            drawOval(c, p(0.08f, 0.28f), Size(w * 0.84f, w * 0.44f), style = thin)
            drawCircle(c, w * 0.13f)
        }
        "globe" -> {
            drawCircle(c, w * 0.4f, style = thin)
            drawOval(c, p(0.32f, 0.1f), Size(w * 0.36f, w * 0.8f), style = thin)
            drawLine(c, p(0.1f, 0.5f), p(0.9f, 0.5f), w * 0.06f)
        }
        "pin" -> {
            drawCircle(c, w * 0.26f, p(0.5f, 0.38f))
            drawPath(path(0.28f, 0.48f, 0.5f, 0.92f, 0.72f, 0.48f), c)
            drawCircle(Color.Black.copy(alpha = 0.5f), w * 0.1f, p(0.5f, 0.38f))
        }
        "hanger" -> {
            drawPath(path(0.1f, 0.78f, 0.5f, 0.46f, 0.9f, 0.78f), c, style = thin)
            drawArc(c, 180f, 270f, false, p(0.4f, 0.14f), Size(w * 0.2f, w * 0.22f), style = thin)
        }
        "trade" -> {
            drawPath(path(0.15f, 0.38f, 0.85f, 0.38f, 0.66f, 0.2f, close = false), c, style = st)
            drawPath(path(0.85f, 0.62f, 0.15f, 0.62f, 0.34f, 0.8f, close = false), c, style = st)
        }
        "paw" -> {
            drawOval(c, p(0.3f, 0.5f), Size(w * 0.4f, w * 0.34f))
            for ((x, y) in listOf(0.22f to 0.36f, 0.38f to 0.22f, 0.6f to 0.22f, 0.76f to 0.36f)) drawCircle(c, w * 0.09f, p(x, y))
        }
        "mail" -> {
            drawRoundRect(c, p(0.1f, 0.22f), Size(w * 0.8f, w * 0.56f), CornerRadius(w * 0.06f))
            drawPath(path(0.12f, 0.26f, 0.5f, 0.56f, 0.88f, 0.26f, close = false), Color.Black.copy(alpha = 0.55f), style = thin)
        }
        "radio" -> {
            drawRoundRect(c, p(0.28f, 0.3f), Size(w * 0.44f, w * 0.62f), CornerRadius(w * 0.08f))
            drawLine(c, p(0.62f, 0.32f), p(0.62f, 0.06f), w * 0.07f, StrokeCap.Round)
            for (k in 0..2) drawLine(Color.Black.copy(alpha = 0.5f), p(0.36f, 0.5f + k * 0.12f), p(0.64f, 0.5f + k * 0.12f), w * 0.05f)
        }
        "reload" -> {
            drawArc(c, -60f, 290f, false, p(0.2f, 0.2f), Size(w * 0.6f, w * 0.6f), style = st)
            drawPath(path(0.72f, 0.1f, 0.78f, 0.42f, 0.5f, 0.32f), c)
        }
        "fish" -> {
            drawOval(c, p(0.08f, 0.28f), Size(w * 0.64f, w * 0.44f)); drawPath(path(0.62f, 0.5f, 0.94f, 0.24f, 0.94f, 0.76f), c)
            drawPath(path(0.34f, 0.3f, 0.5f, 0.14f, 0.54f, 0.32f), c); drawCircle(Color(0xFF17120D), w * 0.05f, p(0.24f, 0.45f))
        }
        "root" -> { // aşağı dallanan kök
            drawLine(c, p(0.5f, 0.08f), p(0.5f, 0.92f), w * 0.14f, StrokeCap.Round)
            drawLine(c, p(0.5f, 0.36f), p(0.18f, 0.78f), w * 0.11f, StrokeCap.Round); drawLine(c, p(0.5f, 0.36f), p(0.82f, 0.78f), w * 0.11f, StrokeCap.Round)
        }
        "dev" -> {
            drawPath(path(0.34f, 0.26f, 0.12f, 0.5f, 0.34f, 0.74f, close = false), c, style = st)
            drawPath(path(0.66f, 0.26f, 0.88f, 0.5f, 0.66f, 0.74f, close = false), c, style = st)
            drawLine(c, p(0.56f, 0.2f), p(0.44f, 0.8f), w * 0.08f, StrokeCap.Round)
        }
        else -> drawCircle(c, w * 0.3f)
    }
}

private fun DrawScope.star(c: Color, cx: Float, cy: Float, r: Float, ri: Float) {
    val w = size.width
    val pth = Path()
    for (k in 0 until 10) {
        val a = -PI / 2 + k * PI / 5
        val rr = if (k % 2 == 0) r else ri
        val x = (cx + cos(a).toFloat() * rr) * w; val y = (cy + sin(a).toFloat() * rr) * w
        if (k == 0) pth.moveTo(x, y) else pth.lineTo(x, y)
    }
    pth.close()
    drawPath(pth, c)
}

/**
 * Skill ağacı simgeleri: her istatistik türü için kodla çizilen vektör glif (görsel dosyası yok, her boyutta keskin).
 * Aile renkleri: hasar kırmızı, kritik sarı, silah turuncu, can yeşil, savunma çelik mavi, çeviklik camgöbeği.
 */
object SkillGlyphs {
    val Damage = Color(0xFFE85A3C)
    val Crit = Color(0xFFF4C542)
    val Weapon = Color(0xFFF09040)
    val Life = Color(0xFF5CCB6E)
    val Defense = Color(0xFF8FB4D8)
    val Agility = Color(0xFF5FD0F0)
    val Core = Color(0xFFE8E0C8)

    fun family(stat: String): Color = when (stat) {
        "MeleeFlat", "FistPct", "DmgPct", "Stun" -> Damage
        "Crit", "CritDmg" -> Crit
        "BladePct", "Reach", "AtkSpeed" -> Weapon
        "HpFlat", "Regen", "Lifesteal", "LastBreath" -> Life
        "DmgTaken", "Reflect", "BlastRes" -> Defense
        "Dodge", "Speed", "RollCd", "Stamina", "IFrame" -> Agility
        else -> Core
    }

    fun familyName(stat: String): String = when (family(stat)) {
        Damage -> "Hasar"; Crit -> "Kritik"; Weapon -> "Silah"; Life -> "Can"; Defense -> "Savunma"; Agility -> "Çeviklik"; else -> "Merkez"
    }

    /** c merkezli, r yarıçaplı kutuya glif çizer. */
    fun DrawScope.glyph(stat: String, c: Offset, r: Float, col: Color) {
        val w = r * 0.16f
        fun p(x: Float, y: Float) = Offset(c.x + x * r, c.y + y * r)
        fun path(vararg pts: Pair<Float, Float>, close: Boolean = true) = Path().apply {
            moveTo(c.x + pts[0].first * r, c.y + pts[0].second * r)
            for (i in 1 until pts.size) lineTo(c.x + pts[i].first * r, c.y + pts[i].second * r)
            if (close) close()
        }
        val dark = Color(0xCC0A0908)
        when (stat) {
            "MeleeFlat", "FistPct" -> { // yumruk: dört parmak boğumu + avuç + başparmak
                for (i in 0..3) drawRoundRect(col, Offset(c.x + (-0.62f + i * 0.31f) * r, c.y - 0.62f * r), Size(0.28f * r, 0.5f * r),
                    androidx.compose.ui.geometry.CornerRadius(0.1f * r))
                drawRoundRect(col, Offset(c.x - 0.62f * r, c.y - 0.25f * r), Size(1.22f * r, 0.75f * r), androidx.compose.ui.geometry.CornerRadius(0.18f * r))
                drawRoundRect(col, Offset(c.x - 0.78f * r, c.y - 0.15f * r), Size(0.36f * r, 0.5f * r), androidx.compose.ui.geometry.CornerRadius(0.15f * r))
                for (i in 0..2) drawLine(dark, p(-0.33f + i * 0.31f, -0.55f), p(-0.33f + i * 0.31f, -0.2f), w * 0.6f)
            }
            "DmgPct" -> { // çapraz iki kılıç
                for (s in listOf(1f, -1f)) {
                    drawLine(col, p(-0.7f * s, 0.7f), p(0.65f * s, -0.65f), w * 1.3f, StrokeCap.Round)
                    drawLine(col, p(-0.55f * s, 0.25f), p(-0.2f * s, 0.6f), w * 1.2f, StrokeCap.Round)
                }
            }
            "BladePct" -> { // katana: ince kavisli bıçak + tsuba + kabza
                drawLine(col, p(-0.55f, 0.55f), p(0.72f, -0.72f), w * 1.4f, StrokeCap.Round)
                drawCircle(col, 0.16f * r, p(-0.38f, 0.38f))
                drawLine(col, p(-0.42f, 0.42f), p(-0.82f, 0.82f), w * 1.8f, StrokeCap.Round)
                drawLine(Color.White.copy(alpha = 0.6f), p(-0.1f, 0.05f), p(0.55f, -0.58f), w * 0.5f)
            }
            "Reach" -> { // iki uçlu ok
                drawLine(col, p(-0.75f, 0f), p(0.75f, 0f), w * 1.3f)
                drawPath(path(-0.85f to 0f, -0.45f to -0.32f, -0.45f to 0.32f), col)
                drawPath(path(0.85f to 0f, 0.45f to -0.32f, 0.45f to 0.32f), col)
            }
            "AtkSpeed" -> { // bıçak + hız çizgileri
                drawLine(col, p(-0.2f, 0.6f), p(0.7f, -0.6f), w * 1.4f, StrokeCap.Round)
                for (i in 0..2) drawLine(col.copy(alpha = 0.8f), p(-0.85f, -0.35f + i * 0.3f), p(-0.3f, -0.35f + i * 0.3f), w * 0.8f, StrokeCap.Round)
            }
            "Crit" -> drawPath(path(0.15f to -0.9f, -0.5f to 0.1f, -0.05f to 0.1f, -0.25f to 0.9f, 0.5f to -0.15f, 0.05f to -0.15f), col) // şimşek
            "CritDmg" -> { // 8 köşeli patlama yıldızı
                val pp = Path()
                for (i in 0 until 16) {
                    val a = i * PI.toFloat() / 8; val rr = if (i % 2 == 0) 0.9f else 0.4f
                    val x = c.x + cos(a) * rr * r; val y = c.y + sin(a) * rr * r
                    if (i == 0) pp.moveTo(x, y) else pp.lineTo(x, y)
                }
                pp.close(); drawPath(pp, col); drawCircle(dark, 0.18f * r, c)
            }
            "Stun" -> { // baş dönmesi: üç yıldız yayı
                for (i in 0..2) {
                    val a = -PI.toFloat() * (0.15f + i * 0.35f)
                    star(Offset(c.x + cos(a) * 0.55f * r, c.y + sin(a) * 0.35f * r + 0.15f * r), 0.28f * r, col)
                }
                drawArc(col.copy(alpha = 0.6f), 200f, 140f, false, Offset(c.x - 0.7f * r, c.y - 0.3f * r), Size(1.4f * r, 0.9f * r), style = Stroke(w * 0.7f))
            }
            "Lifesteal" -> { // kan damlası + diş
                val d = Path().apply {
                    moveTo(c.x, c.y - 0.85f * r)
                    cubicTo(c.x + 0.7f * r, c.y - 0.1f * r, c.x + 0.6f * r, c.y + 0.75f * r, c.x, c.y + 0.75f * r)
                    cubicTo(c.x - 0.6f * r, c.y + 0.75f * r, c.x - 0.7f * r, c.y - 0.1f * r, c.x, c.y - 0.85f * r)
                }
                drawPath(d, Color(0xFFE04848))
                drawPath(path(-0.25f to 0.05f, -0.1f to 0.05f, -0.17f to 0.4f), Color.White)
                drawPath(path(0.1f to 0.05f, 0.25f to 0.05f, 0.17f to 0.4f), Color.White)
            }
            "HpFlat" -> heart(c, r, col)
            "LastBreath" -> { // kalp + hale
                heart(Offset(c.x, c.y + 0.12f * r), r * 0.85f, col)
                drawOval(Color(0xFFFFE680), Offset(c.x - 0.5f * r, c.y - 0.95f * r), Size(1f * r, 0.32f * r), style = Stroke(w * 0.8f))
            }
            "Regen" -> { // artı + yaprak
                drawLine(col, p(-0.2f, -0.65f), p(-0.2f, 0.45f), w * 2f); drawLine(col, p(-0.75f, -0.1f), p(0.35f, -0.1f), w * 2f)
                drawOval(col, Offset(c.x + 0.25f * r, c.y + 0.2f * r), Size(0.55f * r, 0.35f * r))
            }
            "DmgTaken" -> shield(c, r, col, dark)
            "Reflect" -> { // kalkan + seken ok
                shield(c, r * 0.9f, col, dark)
                drawLine(Color.White, p(-0.95f, -0.8f), p(-0.05f, -0.1f), w)
                drawLine(Color.White, p(-0.05f, -0.1f), p(0.85f, -0.75f), w)
                drawPath(path(0.95f to -0.85f, 0.6f to -0.8f, 0.82f to -0.55f), Color.White)
            }
            "BlastRes" -> { // bomba + kalkan çizgisi
                drawCircle(col, 0.55f * r, Offset(c.x - 0.1f * r, c.y + 0.15f * r))
                drawLine(col, p(0.2f, -0.25f), p(0.5f, -0.6f), w * 1.2f)
                star(p(0.6f, -0.72f), 0.25f * r, Color(0xFFFFB040))
                drawArc(Color.White.copy(alpha = 0.7f), 200f, 70f, false, Offset(c.x - 0.5f * r, c.y - 0.25f * r), Size(0.6f * r, 0.6f * r), style = Stroke(w * 0.6f))
            }
            "Dodge" -> { // hayalet
                val g = Path().apply {
                    moveTo(c.x - 0.6f * r, c.y + 0.8f * r)
                    lineTo(c.x - 0.6f * r, c.y - 0.1f * r)
                    cubicTo(c.x - 0.6f * r, c.y - 0.95f * r, c.x + 0.6f * r, c.y - 0.95f * r, c.x + 0.6f * r, c.y - 0.1f * r)
                    lineTo(c.x + 0.6f * r, c.y + 0.8f * r)
                    lineTo(c.x + 0.3f * r, c.y + 0.55f * r); lineTo(c.x, c.y + 0.8f * r); lineTo(c.x - 0.3f * r, c.y + 0.55f * r); close()
                }
                drawPath(g, col)
                drawCircle(dark, 0.12f * r, p(-0.22f, -0.15f)); drawCircle(dark, 0.12f * r, p(0.22f, -0.15f))
            }
            "Speed" -> { // kanatlı bot
                drawPath(path(-0.45f to -0.7f, 0.05f to -0.7f, 0.05f to 0.25f, 0.75f to 0.4f, 0.75f to 0.75f, -0.45f to 0.75f), col)
                for (i in 0..2) drawLine(col.copy(alpha = 0.85f), p(-0.5f, -0.5f + i * 0.22f), p(-0.95f, -0.65f + i * 0.2f), w * 0.9f, StrokeCap.Round)
            }
            "RollCd" -> { // dönen oklar
                drawArc(col, -60f, 260f, false, Offset(c.x - 0.65f * r, c.y - 0.65f * r), Size(1.3f * r, 1.3f * r), style = Stroke(w * 1.4f))
                val a = (200f * PI / 180f).toFloat()
                val tip = Offset(c.x + cos(a) * 0.65f * r, c.y + sin(a) * 0.65f * r)
                drawPath(Path().apply { moveTo(tip.x - 0.35f * r, tip.y - 0.05f * r); lineTo(tip.x + 0.1f * r, tip.y - 0.35f * r); lineTo(tip.x + 0.15f * r, tip.y + 0.2f * r); close() }, col)
            }
            "Stamina" -> { // rüzgâr çizgileri
                for (i in 0..2) drawArc(col, 180f, 200f, false, Offset(c.x - (0.75f - i * 0.12f) * r, c.y + (-0.7f + i * 0.45f) * r),
                    Size((1.3f - i * 0.25f) * r, 0.5f * r), style = Stroke(w * 1.1f, cap = StrokeCap.Round))
            }
            "IFrame" -> { // kum saati
                drawPath(path(-0.55f to -0.8f, 0.55f to -0.8f, 0f to 0f), col)
                drawPath(path(-0.55f to 0.8f, 0.55f to 0.8f, 0f to 0f), col)
                drawLine(col, p(-0.65f, -0.85f), p(0.65f, -0.85f), w * 1.2f); drawLine(col, p(-0.65f, 0.85f), p(0.65f, 0.85f), w * 1.2f)
            }
            else -> { // merkez: kafatası
                drawCircle(col, 0.6f * r, Offset(c.x, c.y - 0.12f * r))
                drawRoundRect(col, Offset(c.x - 0.35f * r, c.y + 0.2f * r), Size(0.7f * r, 0.45f * r), androidx.compose.ui.geometry.CornerRadius(0.1f * r))
                drawCircle(dark, 0.17f * r, p(-0.22f, -0.15f)); drawCircle(dark, 0.17f * r, p(0.22f, -0.15f))
                drawPath(path(0f to 0.05f, -0.08f to 0.22f, 0.08f to 0.22f), dark)
            }
        }
    }

    private fun DrawScope.star(c: Offset, r: Float, col: Color) {
        val pp = Path()
        for (i in 0 until 10) {
            val a = -PI.toFloat() / 2 + i * PI.toFloat() / 5; val rr = if (i % 2 == 0) r else r * 0.45f
            val x = c.x + cos(a) * rr; val y = c.y + sin(a) * rr
            if (i == 0) pp.moveTo(x, y) else pp.lineTo(x, y)
        }
        pp.close(); drawPath(pp, col)
    }

    private fun DrawScope.heart(c: Offset, r: Float, col: Color) {
        val h = Path().apply {
            moveTo(c.x, c.y + 0.8f * r)
            cubicTo(c.x - 1.1f * r, c.y, c.x - 0.6f * r, c.y - 0.95f * r, c.x, c.y - 0.35f * r)
            cubicTo(c.x + 0.6f * r, c.y - 0.95f * r, c.x + 1.1f * r, c.y, c.x, c.y + 0.8f * r)
            close()
        }
        drawPath(h, col)
        drawCircle(Color.White.copy(alpha = 0.55f), 0.13f * r, Offset(c.x - 0.38f * r, c.y - 0.3f * r))
    }

    private fun DrawScope.shield(c: Offset, r: Float, col: Color, dark: Color) {
        val s = Path().apply {
            moveTo(c.x, c.y - 0.85f * r)
            lineTo(c.x + 0.7f * r, c.y - 0.55f * r)
            cubicTo(c.x + 0.7f * r, c.y + 0.25f * r, c.x + 0.35f * r, c.y + 0.65f * r, c.x, c.y + 0.9f * r)
            cubicTo(c.x - 0.35f * r, c.y + 0.65f * r, c.x - 0.7f * r, c.y + 0.25f * r, c.x - 0.7f * r, c.y - 0.55f * r)
            close()
        }
        drawPath(s, col)
        drawLine(dark, Offset(c.x, c.y - 0.7f * r), Offset(c.x, c.y + 0.7f * r), r * 0.1f)
    }


    private fun Color.lighten(f: Float) = Color(red + (1f - red) * f, green + (1f - green) * f, blue + (1f - blue) * f, alpha)
    private fun Color.darken(f: Float) = Color(red * (1f - f), green * (1f - f), blue * (1f - f), alpha)

    /**
     * V18 düğüm gövdesi: gölge, metal çerçeve (açık: altın, alınabilir: aile renginde, kilitli: çelik), mücevher yuva, parlak yansıma.
     * k: 0 küçük, 1 belirgin (çentikli halka), 2 anahtar (kıvılcımlı yıldız çerçeve, dönen ışık).
     */
    fun DrawScope.treeNode(p: Offset, r: Float, k: Int, own: Boolean, av: Boolean, fam: Color, pulse: Float, time: Float) {
        val metal = when {
            own -> listOf(Color(0xFFFFF4B8), Color(0xFFD9A22E), Color(0xFF7A5410), Color(0xFFF2CE5C), Color(0xFFFFF4B8))
            av -> listOf(fam.lighten(0.6f), fam, fam.darken(0.55f), fam.lighten(0.2f), fam.lighten(0.6f))
            else -> listOf(Color(0xFF7C7C84), Color(0xFF45454C), Color(0xFF26262B), Color(0xFF5E5E66), Color(0xFF7C7C84))
        }
        // gölge
        drawCircle(Color(0xA0000000), r * 1.16f, Offset(p.x, p.y + r * 0.14f))
        if (own) drawCircle(Brush.radialGradient(listOf(fam.copy(alpha = 0.6f), Color.Transparent), p, r * 2.6f), r * 2.6f, p)
        if (av) drawCircle(fam.copy(alpha = 0.2f + 0.4f * pulse), r * (1.42f + 0.14f * pulse), p, style = Stroke(r * 0.12f))
        when (k) {
            2 -> {
                // yıldız çerçeve: 8 sivri uç, çift katman; sahipse ışık dönerek uçlarda parlar
                rotate(if (own) time * 10f else 0f, p) {
                    val star = Path()
                    for (i in 0 until 16) {
                        val a = i * PI.toFloat() / 8 + PI.toFloat() / 16
                        val rr = if (i % 2 == 0) r * 1.32f else r * 1.02f
                        val x = p.x + cos(a) * rr; val y = p.y + sin(a) * rr
                        if (i == 0) star.moveTo(x, y) else star.lineTo(x, y)
                    }
                    star.close()
                    drawPath(star, Brush.sweepGradient(metal, p))
                    drawPath(star, Color(0xFF0A0908), style = Stroke(r * 0.07f))
                    for (i in 0 until 8) {
                        val a = i * PI.toFloat() / 4 + PI.toFloat() / 8
                        val q = Offset(p.x + cos(a) * r * 1.2f, p.y + sin(a) * r * 1.2f)
                        drawCircle(if (own) Color(0xFFFFFFFF) else metal[0], r * 0.07f, q)
                    }
                }
                drawCircle(Brush.sweepGradient(metal.reversed(), p), r * 0.96f, p)
            }
            1 -> {
                drawCircle(Brush.sweepGradient(metal, p), r * 1.08f, p)
                // çentikler: halkada 6 küçük kabartı
                for (i in 0 until 6) {
                    val a = i * PI.toFloat() / 3
                    drawCircle(metal[1], r * 0.1f, Offset(p.x + cos(a) * r * 1.08f, p.y + sin(a) * r * 1.08f))
                }
            }
            else -> drawCircle(Brush.sweepGradient(metal, p), r * 1.04f, p)
        }
        drawCircle(Color(0xFF0A0908), r * 0.84f, p)
        // mücevher yuva
        val inner = when {
            own -> listOf(fam.lighten(0.45f), fam, fam.darken(0.6f))
            av -> listOf(Color(0xFF2A261E), Color(0xFF16140F), Color(0xFF0C0B09))
            else -> listOf(Color(0xFF1B1A17), Color(0xFF111010), Color(0xFF090908))
        }
        drawCircle(Brush.radialGradient(inner, Offset(p.x - r * 0.2f, p.y - r * 0.25f), r * 0.95f), r * 0.78f, p)
        if (av) drawCircle(fam.copy(alpha = 0.35f), r * 0.78f, p, style = Stroke(r * 0.08f))
        // üst-sol yansıma
        drawArc(Color.White.copy(alpha = if (own) 0.45f else 0.18f), 200f, 70f, false, Offset(p.x - r * 0.62f, p.y - r * 0.62f), Size(r * 1.24f, r * 1.24f),
            style = Stroke(r * 0.1f, cap = StrokeCap.Round))
    }
}
