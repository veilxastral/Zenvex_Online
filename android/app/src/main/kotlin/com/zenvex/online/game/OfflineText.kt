package com.zenvex.online.game

/**
 * Çevrimdışı sürümün metinleri: başka oyuncu, klan, sohbet ya da mağaza isteyen cümlelerin tek oyunculu karşılıkları.
 * Metinler Rust çekirdeğinden, ekranlardan ve [LocalServer]'dan gelir; hepsi [I18n.t]'den geçtiği için değişim tek yerde
 * yapılır ve çağrı yerlerine dokunulmaz. Çevrimiçi sürümde hiçbir şey değişmez.
 */
object OfflineText {
    private val MAP = mapOf(
        // öğretici ve görevler
        "Ödüller, destek yanıtları ve klan davetleri postana gelir. Sağ üstteki zarf tuşuna dokun." to
            "Ödüller, duyurular ve sipariş ettiğin araçlar postana gelir. Sağ üstteki zarf tuşuna dokun.",
        "5. seviyede sohbet açılır; diğer hayatta kalanlarla konuşabilirsin." to "Her seviyede canın ve yumruğun güçlenir, elmas da kazanırsın.",
        "Öğretici bitti. Sohbet açıldı; yalnız değilsin. Yolun açık olsun!" to "Öğretici bitti. Artık kendi ayaklarının üstündesin. Yolun açık olsun!",
        "Şehri tanıdın. Titan büyük ganimet bırakır ama klansız gidene mezar olur." to "Şehri tanıdın. Titan büyük ganimet bırakır ama hazırlıksız gidene mezar olur.",
        "Asıl savaş Cephe Hattı'nda: devlet üsleri ve klanların kapıştığı yer. Oraya Büyücü Aldric götürür." to
            "Asıl savaş Cephe Hattı'nda: elli devlet üssü orada. Oraya Büyücü Aldric götürür.",
        "Hava saldırısını sağ atlattın! Gerçek üslerde de olur: tuttuğun üssü klanınla savunmalısın. Artık hazırsın asker." to
            "Hava saldırısını sağ atlattın! Gerçek üslerde de olur: tuttuğun üssü devlet er geç geri almaya gelir. Artık hazırsın asker.",
        "Doğuda, devlet üslerinin ve klanların kapıştığı yer: Cephe Hattı." to "Doğuda, devlet üslerinin sıralandığı savaş alanı: Cephe Hattı.",
        "Cephe sıcak demek. Klanınla gitmeden üs almaya kalkma." to "Cephe sıcak demek. Ağır zırhın ve iksirin olmadan üs almaya kalkma.",
        "Tek başına gidilmez. Klanınla git, ağır silah ve bol iksir al. Titan'ı yenersen senin adın destan olur." to
            "Hazırlıksız gidilmez. Köpeğini, ağır silahını ve bol iksir al. Titan'ı yenersen senin adın destan olur.",
        // NPC konuşmaları
        "Üsleri klanınla ele geçirirsin; tuttuğun üs klanına tecrübe ve ödül kazandırır." to "Ele geçirdiğin üs sana düzenli sevkiyat yollar; ganimet postana gelir.",
        "Motosiklet tek kişilik ama çeviktir. Araba iki kişiliktir; yanına bir arkadaşını al." to "Motosiklet çeviktir, araba dayanıklı. Hangisini süreceğin yola bağlı.",
        "Askerleri temizleyip klanınla bayrağın dibinde on saniye durursan üs klanının olur." to "Askerleri temizleyip bayrağın dibinde on saniye durursan üs senin olur.",
        "Üs almak için önce askerleri temizle, sonra bayrak halkasında on saniye dur. Klanın yoksa üs tutamazsın." to
            "Üs almak için önce askerleri temizle, sonra bayrak halkasında on saniye dur. Dördüncü sevkiyattan sonra devlet üssü geri alır.",
        "Cephe Hattı'nda klanların gece boyu çatıştığı söyleniyor." to "Cephe Hattı'ndan gece boyu silah sesleri geldiği söyleniyor.",
        // eşya ve bölge açıklamaları
        "Yetenek ağacında ve Elmas Sandığı'nda harcanır; Mağaza'dan alınır." to "Yetenek ağacında harcanır. Seviye atlayınca, sezon biletinden ve etkinliklerden kazanılır.",
        "Devlet ve klan üslerinin kapıştığı savaş alanı. Zombi yok: üsleri askerler (botlar) korur. Klanınla üs ele geçir." to
            "Devlet üslerinin sıralandığı savaş alanı. Zombi yok: üsleri askerler korur. Üs ele geçir, sevkiyatını al.",
        // harita ve üs kartı
        "Klanının Üssü" to "Senin Üssün",
        "Devlet Üssü Ödül Vermez; Klanla Ele Geçir" to "Ele Geçir: Sevkiyatı Postana Gelsin",
        "Klana Dakikada 15 Tecrübe" to "Sevkiyatlar Postana Gelir",
        // etkinlik ve unvan
        "Kan Ayı etkinliğinde ilk 10'a girince açılır" to "Kan Ayı etkinliğinin ikinci hedefinde açılır",
        "Sıralamada İlk 10'a Ya Da Bir Etkinlikte İlk 3'e Girince Unvan Kazanırsın. Etkinlik Unvanları 30 Gün Geçerlidir." to
            "Bir Etkinliğin Son Üç Hedefine Ulaşınca Unvan Kazanırsın. Etkinlik Unvanları 30 Gün Geçerlidir.",
        // bilgi penceresi
        "Bir klana katıl ya da kendi klanını kur. Klanınla devlet üslerine baskın yap, üssü ele geçir ve klan deponu doldur." to
            "Cephe Hattı'ndaki elli devlet üssüne baskın yap. Askerleri temizle, bayrağı al; ganimet postana gelsin.",
        "Haritada askerlerin koruduğu devlet üsleri var. Keşfettiğinde üssün vereceği ödülü ve kalan süreyi haritada görürsün. Klan olarak ele geçir, süre bitene kadar savun." to
            "Haritada askerlerin koruduğu devlet üsleri var. Keşfettiğinde üssün vereceği ödülü ve kalan süreyi haritada görürsün. Ele geçirince dört sevkiyat boyunca senin kalır.",
        "Ödül postaları, etkinlik duyuruları, arkadaşlık istekleri ve klan davetleri geldiğinde sana haber verelim mi?" to
            "Aracın hazır olunca, üssünden sevkiyat gelince ve yeni etkinlik başlayınca sana haber verelim mi?",
    )

    private val TRIGGER = Regex("""[Kk]lan|[Ss]ohbet|Mağaza|[Ss]ıra|sıcak demek|iki kişiliktir|klansız|ilk 10|Tek başına|Takas|takas""")
    private val cache = object : LinkedHashMap<String, String>(128, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?) = size > 600
    }

    fun swap(s: String): String {
        if (Mode.online || s.length < 6 || !TRIGGER.containsMatchIn(s)) return s
        synchronized(cache) { cache[s]?.let { return it } }
        val r = find(s)
        synchronized(cache) { cache[s] = r }
        return r
    }

    /** Birebir; olmazsa satır satır, "A · B" parçaları ve "Metin (ödüller)" biçimi */
    private fun find(s: String): String {
        MAP[s]?.let { return it }
        for (sep in listOf("\n", " · ")) if (s.contains(sep)) return s.split(sep).joinToString(sep) { find(it) }
        val o = s.lastIndexOf(" (")
        if (o > 0 && s.endsWith(")")) MAP[s.substring(0, o)]?.let { return it + s.substring(o) }
        return s
    }
}
