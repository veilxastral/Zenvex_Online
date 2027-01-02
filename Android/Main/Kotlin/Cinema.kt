package com.zenvex.online.game

import kotlin.math.max
import kotlin.math.min

/**
 * Oyun içi sahnenin görüntüsü: çekimler, sinema bandı, karartma, konuşma satırı ve atlama halkası.
 * Kamera, kişiler ve zaman çizelgesi Rust'tadır (Scene.rs, Scenes.txt); çekimleri ekran kartında Film.rs çizer.
 */
class Cinema(private val assets: android.content.res.AssetManager) {
    private val now = FloatArray(29)
    private val fill = Ink()
    private val ring = Ink(line = true)
    private var band = 0f
    private var who = ""
    private var lines: List<String> = emptyList()
    private var text = ""
    private var shown = 0f
    private var time = 0f
    private var last = 0f
    /** parmak ekranda: atlama halkası dolar */
    /** Parmağın indiği an; 0: ekranda parmak yok, -1: sahne atlandı, parmağın kalkması bekleniyor */
    @Volatile private var pressed = 0L
    @Volatile private var skip = false
    private var hold = 0f
    private var age = 0f
    private var held = 0f
    private var filmT = 0f
    private var voiced: Voices.Pack? = null

    val on get() = now[0] > 0.5f
    val x get() = now[1]
    val y get() = now[2]
    val width get() = now[3]
    val light: FloatArray? get() = if (on) floatArrayOf(now[5], now[6], now[7]) else null

    /** Rust kaydını okur; atlama halkası dolduysa `true` döner */
    fun poll(handle: Long, dt: Float): Boolean {
        // çizim daha açılmadıysa sahnenin saati bekler: ilk saniyeler kaçmaz
        val wait = on && filming && !shown(now[9].toInt() - 1) && held < 6f
        held = if (wait) held + dt else 0f
        Native.scene(handle, now, if (wait) 1 else 0)
        if (voiced !== Voices.pack) { voiced = Voices.pack; Voices.pack?.let { Native.sceneVoices(handle, it.times) } }
        filmT += dt
        band += ((if (on && !airing) 1f else 0f) - band) * min(1f, dt * 5f)
        shown += dt; headT += dt; stillT += dt; newsT += dt
        age = if (on) age + dt else 0f
        if (!on) { hold = 0f; pressed = 0L; skip = false; if (band < 0.02f) band = 0f; return false }
        val since = pressed
        hold = if (since > 0L) (android.os.SystemClock.uptimeMillis() - since) / 1000f else (hold - dt * 3f).coerceAtLeast(0f)
        if (hold >= HOLD && since > 0L) { skip = true; pressed = -1L }
        if (!skip) return false
        skip = false; hold = 0f
        return true
    }

    /** Basılı tutma gerçek saatle ölçülür: kare yavaş gelse de sahne zamanında atlanır */
    fun touch(down: Boolean) {
        val now = android.os.SystemClock.uptimeMillis(); val since = pressed
        if (down) { if (since == 0L) pressed = now; return }
        if (since > 0L && now - since >= HOLD * 1000f) skip = true
        pressed = 0L
    }

    fun say(speaker: String, line: String, seconds: Float) { who = speaker; text = line; lines = emptyList(); shown = 0f; time = seconds; Voices.speak(line) }
    private var head = ""
    private var headT = 0f
    private var headFor = 0f
    /** Perdenin ortasında büyük yazı: yerinden oynamadan belirir ve söner */
    fun title(line: String, seconds: Float) { head = Voices.word(line); headT = 0f; headFor = seconds }
    fun end() { time = 0f; headFor = 0f; stillFor = 0f; newsFor = 0f; Audio.filmStop(1.6f) }

    // ------------------------------------------------------------------ haber yayını
    private var news = ""; private var newsT = 0f; private var newsFor = 0f; private var airFrom = -1f
    /** Yayın sürüyor: görüntü televizyon camının arkasındadır, sinema bandı kapalıdır */
    val airing get() = on && newsT < newsFor
    /** Haber bandı: yazılar yerinden oynamaz, yalnız belirir */
    fun news(line: String, seconds: Float) { if (!airing) airFrom = age; news = Voices.word(line); newsT = 0f; newsFor = seconds }

    // ------------------------------------------------------------------ çekimler
    private val sheets = Sheets(assets, PICTURES.flatMap { n -> listOf("Back", "Cast", "Depth").map { "Film/${n}_$it.webp" } }, null)
    private val shot = FloatArray(28)
    private val filming get() = now[9] > 0.5f
    private fun shown(picture: Int) = ready == picture
    private var ready = -1
    /** Ekranda sahnenin dünyası değil bir çizim var */
    val pictured get() = on && (filming || mapped)
    /** Perde simsiyah: dünya çizilmez, yalnız zemini arkada hazırlanır */
    val dark get() = on && !pictured && now[4] > 0.997f
    private var stillT = 0f
    private var stillFor = 0f
    /** Yayılma haritası: dosyası yoktur, ekran kartında çizilir */
    private val mapped get() = stillT < stillFor
    fun picture(seconds: Float) { stillT = 0f; stillFor = seconds }

    fun drawPicture(c: Painter, sw: Float, sh: Float) {
        val fine = Settings.current.fx
        // zayıf ayarda çizimler küçük açılır; derinlik haritası hep bütündür
        sheets.limit = { n -> if (fine >= 2 || n % 3 == 2) 0 else 1280 }
        if (!filming) {
            val p = (stillT / stillFor).coerceIn(0f, 1f)
            fill.color = 0xFF000000.toInt(); c.drawRect(0f, 0f, sw, sh, fill)
            c.effect(sw / 2f, sh / 2f, sw / 2f, sh / 2f, 0.3f, 24, 0.06f + 0.94f * p, 0f, 0xFFFF3A1E.toInt(), 0xFFFFF0D0.toInt())
            val cut = max(0.5f - stillT, 0.45f - (stillFor - stillT)) * 2f
            if (cut > 0f) c.effect(sw / 2f, sh / 2f, sw / 2f, sh / 2f, 0.3f, 26, 0f, cut.coerceAtMost(if (Settings.current.reduceFlash) 0.5f else 1f), -1, -1)
            ahead(c, 5)
            return
        }
        val k = (now[9].toInt() - 1).coerceIn(PICTURES.indices)
        val pages = (0..2).map { sheets.get(k * 3 + it, c) }
        if (pages.any { it == null }) { fill.color = 0xFF000000.toInt(); c.drawRect(0f, 0f, sw, sh, fill); return }
        ready = k
        val calm = Settings.current.reduceMotion; val dim = Settings.current.reduceFlash
        shot[0] = filmT
        System.arraycopy(now, 10, shot, 1, 18)
        if (calm) { shot[9] = 0f; shot[6] *= 0.4f }
        if (dim) { shot[11] *= 0.25f; shot[13] = min(shot[13], 0.6f) }
        shot[19] = fine.toFloat()
        Voices.mouth(shot, 20, SPEAKERS[PICTURES[k]] == who)
        shot[25] = now[8]; shot[26] = if (calm) 0f else now[28]; shot[27] = if (dim) 1f else 0f
        c.film(pages[0]!!.id, pages[1]!!.id, pages[2]!!.id, k, shot)
        if (PICTURES[k] != "Fire" && PICTURES[k] != "Gate") ahead(c, k + 1)
        sheets.trim(500, c) { it / 3 in k..k + 1 }
    }
    /** Sıradaki çizim arka planda açılır; ekran kartına her karede en çok bir sayfa gider */
    private fun ahead(c: Painter, k: Int) { if (k < PICTURES.size) for (i in 0..2) if (sheets.get(k * 3 + i, c) == null) return }
    /** Resimler bitince ekran kartındaki yerleri boşalır */
    fun rest(c: Painter) { ready = -1; sheets.trim(20000, c) }

    /** [say]: yazı, sol başı, taban, boy, renk, büyük yazı tipi mi. Yazı yerinden oynamaz, yalnız belirir ve söner. */
    fun draw(c: Painter, sw: Float, sh: Float, d: Float, font: android.graphics.Typeface, display: android.graphics.Typeface, say: (String, Float, Float, Float, Int, Boolean) -> Unit) {
        if (on && !pictured && now[4] > 0.003f) { fill.color = (now[4] * 255).toInt().coerceIn(0, 255) shl 24; c.drawRect(0f, 0f, sw, sh, fill) }
        // çekimde perde 2,39:1'dir; oyun dünyasındaki sahnede bantlar biraz daha kalındır
        val h = (if (filming) max(sh * 0.03f, (sh - sw / 2.39f) / 2f) else sh * 0.115f) * band
        if (band > 0f) { fill.color = 0xFF000000.toInt(); c.drawRect(0f, 0f, sw, h, fill); c.drawRect(0f, sh - h, sw, sh, fill) }
        if (airing) bulletin(c, sw, sh, d, display, say)
        if (shown < time) {
            // konuşma: uzun çeviri en çok üç satıra bölünür; oyun sürerken altta, sahnede bandın üstünde
            val size = 17f * d
            if (lines.isEmpty() || last != sw) { last = sw; lines = wrap(Voices.word(text), size, font, sw * (if (on) 0.7f else 0.46f)) }
            val alpha = min(1f, min(shown * 5f, (time - shown) * 4f)).coerceAtLeast(0f)
            val a = (alpha * 255).toInt() shl 24
            val top = sh - (if (airing) 62f * d else h) - (lines.size * 23f + (if (on) 6f else 18f)) * d
            val name = Voices.word(who)
            if (name.isNotEmpty()) { fill.typeface = font; fill.textSize = 14f * d; say(name, (sw - fill.measureText(name)) / 2, top - 8f * d, 14f * d, a or 0xFFB347, false) }
            // satır konuşmayla birlikte bütün olarak belirir
            fill.typeface = font; fill.textSize = size
            lines.forEachIndexed { i, l -> say(l, (sw - fill.measureText(l)) / 2, top + (i * 23f + 16f) * d, size, a or 0xFFFFFF, false) }
        }
        if (!on) return
        if (headT < headFor) {
            val alpha = min(headT / 0.9f, (headFor - headT) / 0.7f).coerceIn(0f, 1f)
            fill.typeface = display
            var size = 46f * d; fill.textSize = size
            val wide = fill.measureText(head); if (wide > sw * 0.8f) { size *= sw * 0.8f / wide; fill.textSize = size }
            val w = fill.measureText(head); val y = sh / 2 + size * 0.35f
            say(head, (sw - w) / 2, y, size, ((alpha * 255).toInt() shl 24) or 0xFFE2A8, true)
            fill.color = ((alpha * 170).toInt() shl 24) or 0xC98A3A
            c.drawRect((sw - w) / 2, y + size * 0.5f, (sw + w) / 2, y + size * 0.5f + 1.5f * d, fill)
        }
        // atlama işareti yalnız dokununca ve sahnenin başında görünür
        val hint = min(1f, max(hold * 6f, 3.2f - age)).coerceAtLeast(0f)
        if (hint <= 0f) return
        val cx = sw - 34f * d; val cy = h / 2f + 4f * d; val a = (hint * 144).toInt() shl 24
        val note = I18n.t("Atlamak için basılı tut")
        fill.typeface = font; fill.textSize = 11f * d
        say(note, cx - 20f * d - fill.measureText(note), cy + 4f * d, 11f * d, a or 0xFFFFFF, false)
        ring.strokeWidth = 3f * d; ring.color = (a ushr 1 and 0x7F000000) or 0xFFFFFF; c.drawCircle(cx, cy, 11f * d, ring)
        ring.color = 0xFFFFD84A.toInt(); if (hold > 0f) c.drawArc(cx - 11f * d, cy - 11f * d, cx + 11f * d, cy + 11f * d, -90f, 360f * min(1f, hold / HOLD), false, ring)
    }

    /** Kanalın yazıları: solda kırmızı CANLI, altta başlık; hiçbiri kaymaz */
    private fun bulletin(c: Painter, sw: Float, sh: Float, d: Float, display: android.graphics.Typeface, say: (String, Float, Float, Float, Int, Boolean) -> Unit) {
        val a = (min(1f, newsT * 4f) * 255).toInt(); val left = 26f * d; val right = sw - 26f * d; val base = sh - 18f * d
        fun box(l: Float, t: Float, r: Float, b: Float, color: Int, k: Float = 1f) { fill.color = ((a * k).toInt() shl 24) or color; c.drawRect(l, t, r, b, fill) }
        fun wide(s: String, size: Float, f: android.graphics.Typeface): Float { fill.typeface = f; fill.textSize = size; return fill.measureText(s) }
        // kanal ve canlı işareti
        val live = Voices.word("CANLI"); val name = Voices.word("KUZEY HABER"); val lw = wide(live, 14f * d, display); val nw = wide(name, 14f * d, display); val top = 16f * d
        box(left, top, left + lw + 28f * d, top + 21f * d, 0xC4201C)
        if (newsT % 1.2f < 0.75f) { fill.color = (a shl 24) or 0xFFFFFF; c.drawCircle(left + 11f * d, top + 10.5f * d, 3.2f * d, fill) }
        say(live, left + 19f * d, top + 15f * d, 14f * d, (a shl 24) or 0xFFFFFF, true)
        box(left + lw + 28f * d, top, left + lw + nw + 46f * d, top + 21f * d, 0x10161E, 0.85f)
        say(name, left + lw + 37f * d, top + 15f * d, 14f * d, (a shl 24) or 0xE8EEF2, true)
        // başlık: dar ekranda ya da uzun çeviride küçülür
        var size = 25f * d; val room = right - left; val w = wide(news, size, display); if (w > room) size *= room / w
        box(0f, base - 36f * d, sw, sh, 0x101A26, 0.94f); box(0f, base - 36f * d, 12f * d, sh, 0xC4201C); box(0f, base - 38f * d, sw, base - 36f * d, 0xC4201C)
        say(news, left, (base - 36f * d + sh) / 2f + size * 0.36f, size, (a shl 24) or 0xFFFFFF, true)
    }

    /** Satırlara böler; sözcükleri boşlukla ayrılmayan yazılarda (Çince, Japonca, Tayca, Laoca, Khmerce, Birmanca) dilin kendi bölme yerleri kullanılır */
    private fun wrap(s: String, size: Float, font: android.graphics.Typeface, max: Float): List<String> {
        fill.typeface = font; fill.textSize = size
        if (fill.measureText(s) <= max) return listOf(s)
        val cuts = java.text.BreakIterator.getLineInstance(java.util.Locale.forLanguageTag(Voices.code)).apply { setText(s) }
        val out = ArrayList<String>(); var from = 0; var last = 0; var at = cuts.next()
        // satırlar birbirine yakın uzunlukta olsun: iki satıra sığıyorsa ortadan bölünür
        val even = max(max * 0.55f, min(max, fill.measureText(s) / kotlin.math.ceil(fill.measureText(s) / max) * 1.12f))
        while (at != java.text.BreakIterator.DONE) {
            if (last > from && fill.measureText(s.substring(from, at).trimEnd()) > even) { out += s.substring(from, last).trim(); from = last }
            last = at; at = cuts.next()
        }
        return out + s.substring(from).trim()
    }

    private companion object {
        const val HOLD = 0.8f
        /** Sıra Scene.rs PICTURES ve Film.txt ile aynıdır */
        val PICTURES = listOf("Road", "Studio", "Miracle", "Hospital", "Change", "General", "Silence", "Camp", "Fire", "Gate", "Dawn")
        /** Çizimde yüzü görünen ve konuşan kişi: ağzı sesiyle oynar */
        val SPEAKERS = mapOf("Studio" to "Spiker", "Silence" to "Spiker", "Miracle" to "Dr. Aldric", "Change" to "Muhabir", "General" to "General Varga", "Camp" to "Küçük Kız", "Fire" to "Küçük Kız")
    }
}

/**
 * Açılışın sesleri: her dilin konuşmaları, altyazıları ve yazıları tek pakettedir (Assets/Voices/<Dil>.pack).
 * Paket: 4 bayt başlık uzunluğu, JSON başlık, ardından art arda Opus kayıtları. Sesler yapay zekâyla üretildi, hiçbiri gerçek bir kişi değildir.
 */
object Voices {
    /** dil kodu → dosya ve dilin kendi adı */
    val LANGUAGES = linkedMapOf(
        "tr" to ("Turkish" to "Türkçe"), "en" to ("English" to "English"), "es" to ("Spanish" to "Español"), "pt" to ("Portuguese" to "Português"), "ru" to ("Russian" to "Русский"),
        "de" to ("German" to "Deutsch"), "fr" to ("French" to "Français"), "it" to ("Italian" to "Italiano"), "id" to ("Indonesian" to "Bahasa Indonesia"), "ar" to ("Arabic" to "العربية"),
        "zh" to ("Chinese" to "中文"), "ja" to ("Japanese" to "日本語"), "ko" to ("Korean" to "한국어"), "hi" to ("Hindi" to "हिन्दी"), "pl" to ("Polish" to "Polski"),
        "vi" to ("Vietnamese" to "Tiếng Việt"), "th" to ("Thai" to "ไทย"), "nl" to ("Dutch" to "Nederlands"), "fa" to ("Persian" to "فارسی"), "uk" to ("Ukrainian" to "Українська"),
        "ur" to ("Urdu" to "اردو"), "bn" to ("Bengali" to "বাংলা"), "cs" to ("Czech" to "Čeština"), "ro" to ("Romanian" to "Română"), "hu" to ("Hungarian" to "Magyar"),
        "ta" to ("Tamil" to "தமிழ்"), "te" to ("Telugu" to "తెలుగు"), "mr" to ("Marathi" to "मराठी"), "gu" to ("Gujarati" to "ગુજરાતી"), "kn" to ("Kannada" to "ಕನ್ನಡ"),
        "ml" to ("Malayalam" to "മലയാളം"), "pa" to ("Punjabi" to "ਪੰਜਾਬੀ"), "or" to ("Odia" to "ଓଡ଼ିଆ"), "ka" to ("Georgian" to "ქართული"), "yue" to ("Cantonese" to "廣東話"),
        "sv" to ("Swedish" to "Svenska"), "da" to ("Danish" to "Dansk"), "no" to ("Norwegian" to "Norsk"), "fi" to ("Finnish" to "Suomi"), "el" to ("Greek" to "Ελληνικά"),
        "he" to ("Hebrew" to "עברית"), "ms" to ("Malay" to "Bahasa Melayu"), "tl" to ("Filipino" to "Filipino"), "sw" to ("Swahili" to "Kiswahili"), "my" to ("Burmese" to "မြန်မာ"),
        "km" to ("Khmer" to "ខ្មែរ"), "lo" to ("Lao" to "ລາວ"), "sk" to ("Slovak" to "Slovenčina"), "bg" to ("Bulgarian" to "Български"), "hr" to ("Croatian" to "Hrvatski"),
    )
    class Line(val text: String, val from: Long, val size: Long, val time: Float, val mouth: String)
    class Pack(val code: String, val file: String, val base: Long, val lines: Map<String, Line>, val words: Map<String, String>, val times: FloatArray)

    @Volatile var pack: Pack? = null
        private set
    val code get() = pack?.code ?: I18n.lang
    private var spoken: Line? = null
    private var since = 0L

    /** Seçilen dil; seçilmediyse telefonun dili, o da yoksa arayüzün dili */
    fun chosen(s: Settings): String {
        if (s.voice in LANGUAGES) return s.voice
        val l = java.util.Locale.getDefault()
        val own = when (val c = l.language.lowercase(java.util.Locale.ROOT)) {
            "nb", "nn" -> "no"; "iw" -> "he"; "in" -> "id"; "fil" -> "tl"
            "zh" -> if (l.country == "HK" || l.country == "MO") "yue" else "zh"
            else -> c
        }
        return if (s.language == I18n.deviceDefault() && own in LANGUAGES) own else s.language
    }

    fun load(ctx: android.content.Context) {
        val c = chosen(Settings.current); if (pack?.code == c) return
        val file = "Voices/${LANGUAGES[c]?.first ?: return}.pack"
        pack = runCatching {
            ctx.assets.open(file).use { raw ->
                val data = java.io.DataInputStream(raw); val size = data.readInt(); val head = ByteArray(size); data.readFully(head)
                val o = org.json.JSONObject(String(head, Charsets.UTF_8)); val rows = o.getJSONArray("lines"); val times = FloatArray(rows.length()); val lines = HashMap<String, Line>()
                for (i in 0 until rows.length()) {
                    val r = rows.getJSONObject(i); times[i] = r.getDouble("time").toFloat()
                    lines[r.getString("key")] = Line(r.getString("text"), r.getLong("from"), r.getLong("size"), times[i], r.getString("mouth"))
                }
                val words = o.getJSONObject("words")
                Pack(c, file, 4L + size, lines, words.keys().asSequence().associateWith { words.getString(it) }, times)
            }
        }.onFailure { android.util.Log.w("zenvex", "Ses paketi açılamadı: $file", it) }.getOrNull()
    }

    /** Yazının seçilen dildeki hâli */
    fun word(s: String): String = pack?.let { it.lines[s]?.text ?: it.words[s] } ?: I18n.t(s)

    fun speak(s: String) {
        val p = pack ?: return; val l = p.lines[s] ?: return
        if (l.size <= 0) return
        spoken = l; since = android.os.SystemClock.uptimeMillis()
        Audio.voice(p.file, p.base + l.from, l.size)
    }

    /**
     * Konuşanın ağzı: [at] yerinden başlayarak açıklık, gerilme (eksi: büzülme), dudakların birleşmesi, dişin dudağa değmesi, vurgu.
     * Kayıttaki her harfin anından hesaplandı; saniyede 25 kare, karede 5 rakam.
     */
    fun mouth(out: FloatArray, at: Int, seen: Boolean) {
        for (k in 0 until PARTS) out[at + k] = 0f
        val l = (if (seen) spoken else null) ?: return
        val t = (android.os.SystemClock.uptimeMillis() - since - 60) / 40f; val i = kotlin.math.floor(t).toInt(); val f = t - i
        if (i < 0 || (i + 2) * PARTS > l.mouth.length) return
        for (k in 0 until PARTS) { val a = l.mouth[i * PARTS + k] - '0'; val b = l.mouth[(i + 1) * PARTS + k] - '0'; out[at + k] = (a + (b - a) * f) / 9f }
        out[at + 1] = out[at + 1] * 2.25f - 1f
    }
    private const val PARTS = 5
}
