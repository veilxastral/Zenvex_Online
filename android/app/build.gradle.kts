import java.security.KeyStore
import java.security.MessageDigest
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    // arayüz ekran görüntüsü testleri (emülatörsüz, JVM'de layoutlib ile): ./gradlew :app:recordPaparazziDebug
    id("app.cash.paparazzi")
}

fun signEnv(k: String): String? = System.getenv(k)?.takeIf { it.isNotBlank() }

/** İmza anahtarının sertifika parmak izi (SHA-256, büyük harf). Anahtar henüz yoksa boş. */
fun certSha256(c: com.android.build.api.dsl.ApkSigningConfig): String {
    val f = c.storeFile?.takeIf { it.exists() } ?: return ""
    val pw = c.storePassword?.toCharArray()
    val cert = listOf("PKCS12", "JKS").firstNotNullOfOrNull { type ->
        runCatching { KeyStore.getInstance(type).apply { f.inputStream().use { load(it, pw) } }.getCertificate(c.keyAlias) }.getOrNull()
    } ?: return ""
    return MessageDigest.getInstance("SHA-256").digest(cert.encoded).joinToString("") { "%02X".format(it) }
}

val backendProps = Properties().apply { rootProject.file("../backend.properties").inputStream().use { load(it) } }
fun backend(k: String): String = (signEnv(k) ?: backendProps.getProperty(k).orEmpty()).trim().replace("\"", "")

android {
    namespace = "com.zenvex.online"
    // Android 9 (API 28) ve sonrası; Android 16 (API 36) hedeflenir, Android 17 (API 37) cihazlarda da çalışır
    // Android 17 (API 37) SDK'sıyla derlenir (güncel Compose bunu ister); davranış hedefi Android 16 (API 36)
    compileSdk = 37
    ndkVersion = "27.2.12479018"

    defaultConfig {
        applicationId = "com.zenvex.online"
        minSdk = 26
        targetSdk = 36
        versionCode = (System.getenv("VERSION_CODE") ?: "1").toInt()
        versionName = System.getenv("VERSION_NAME") ?: "0.4.0-beta"
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
        // Arka uç adresleri tek yerde: depo kökündeki backend.properties. Ortam değişkeni varsa o kazanır.
        buildConfigField("boolean", "ONLINE", "${backend("ONLINE") == "true"}")
        buildConfigField("String", "SB_URL", "\"${backend("SB_URL")}\"")
        // Google ile giriş: OAuth "Web application" istemci kimliği
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"${backend("GOOGLE_WEB_CLIENT_ID")}\"")
        buildConfigField("String", "SB_KEY", "\"${backend("SB_KEY")}\"")
        buildConfigField("String", "LEGAL_URL", "\"${backend("LEGAL_URL").ifEmpty { backend("SB_URL") + "/functions/v1/zx-legal" }}\"")
    }

    signingConfigs {
        // İmza anahtarı ve şifresi depoda TUTULMAZ. Üç durum:
        //  - ZENVEX_STORE_FILE: mağaza anahtarı (GitHub Secrets → docs/teknik/YAYIN.md)
        //  - ZENVEX_TEST_STORE_FILE: test derlemesi anahtarı (CI derleme sırasında üretir ve saklar)
        //  - ikisi de yoksa Android'in yerel "debug" anahtarı
        for ((name, prefix) in listOf("store" to "ZENVEX", "test" to "ZENVEX_TEST")) {
            val f = signEnv("${prefix}_STORE_FILE") ?: continue
            create(name) {
                storeFile = file(f)
                storePassword = signEnv("${prefix}_STORE_PASSWORD")
                keyAlias = signEnv("${prefix}_KEY_ALIAS")
                keyPassword = signEnv("${prefix}_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        val test = signingConfigs.findByName("test") ?: signingConfigs.getByName("debug")
        getByName("debug") {
            signingConfig = test
            // uygulama yalnız kendi derlemesinin imzasını kabul eder (Integrity.kt)
            buildConfigField("String", "CERT_SHA256", "\"${certSha256(test)}\"")
        }
        getByName("release") {
            // R8: kod küçültme + karartma (tersine mühendisliği zorlaştırır, APK küçülür)
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            val sign = signingConfigs.findByName("store") ?: test
            signingConfig = sign
            // Play Uygulama İmzalama açıksa telefondaki imza Google'ınkidir: ZENVEX_PLAY_CERT_SHA256 (Play Console → Uygulama bütünlüğü)
            val certs = listOf(certSha256(sign), signEnv("ZENVEX_PLAY_CERT_SHA256").orEmpty().replace(":", "").uppercase()).filter { it.isNotEmpty() }
            buildConfigField("String", "CERT_SHA256", "\"${certs.joinToString(",")}\"")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        // 16 KB sayfa hizası: yerel kütüphaneler sıkıştırılmadan, hizalı paketlenir (Android 15-17)
        jniLibs { useLegacyPackaging = false }
    }
    androidResources {
        noCompress += listOf("png", "wav", "webp", "ogg")
    }
    // yasal metinlerin tek kaynağı (zx-legal web sayfaları da aynı dosyayı okur): assets/legal.json olarak paketlenir
    sourceSets.getByName("main").assets.srcDir(rootProject.file("../supabase/functions/zx-legal/content"))
}

// yayın derlemesinde künye/aydınlatma bilgileri doldurulmamışsa uyar (mağazaya bu hâliyle çıkılmamalı)
val legalJson = rootProject.file("../supabase/functions/zx-legal/content/legal.json")
tasks.matching { it.name == "preReleaseBuild" }.configureEach {
    doFirst {
        if (Regex("\"[A-Z_]+\": \"(\\[DOLDURULACAK[^\"]*)?\"").containsMatchIn(legalJson.readText())) logger.warn("UYARI: legal.json içinde boş künye alanları var (sayfalarda gizlenir); mağaza yayınından önce doldurun.")
    }
}

// Rust kütüphanesini (libzenvex.so) cargo-ndk ile derleyip jniLibs'e koyar.
val rustDir = rootProject.file("../rust")
val jniLibsDir = file("src/main/jniLibs")
val cargoBuild = tasks.register<Exec>("cargoBuild") {
    group = "rust"
    description = "Rust çekirdeğini Android için derler"
    workingDir = rustDir
    val targets = (System.getenv("RUST_ANDROID_TARGETS") ?: "arm64-v8a,armeabi-v7a,x86_64").split(",")
    val args = mutableListOf("cargo", "ndk")
    targets.forEach { args += listOf("-t", it.trim()) }
    args += listOf("-o", jniLibsDir.absolutePath, "build", "--release", "-p", "zenvex_jni")
    // deneme APK'sı (oyna.yml): oyuncu gibi oynayan bot kütüphaneye girer; yayın derlemesinde bu değişken yoktur
    if (System.getenv("ZX_OYUNCU") == "1") args += listOf("--features", "oyuncu")
    commandLine(args)
    inputs.dir(rustDir.resolve("zenvex_core/src"))
    inputs.dir(rustDir.resolve("zenvex_jni/src"))
    outputs.dir(jniLibsDir)
}
tasks.named("preBuild") { dependsOn(cargoBuild) }

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        // sıfır uyarı: CI'da her Kotlin uyarısı derlemeyi durdurur (yerelde yalnız uyarı)
        allWarningsAsErrors.set(System.getenv("CI") == "true")
    }
}

dependencies {
    implementation("com.android.billingclient:billing:9.1.0")
    implementation("androidx.credentials:credentials:1.6.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.6.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.2.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20260814")
    val composeBom = platform("androidx.compose:compose-bom:2026.09.00")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.work:work-runtime-ktx:2.12.0")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("com.squareup.okhttp3:okhttp:5.5.1")
}

// oyun ekranı görüntü testleri (GameShotsTest) Rust çekirdeğini bilgisayar için derlenmiş haliyle yükler:
// (cd rust && cargo build -p zenvex_jni --release) → rust/target/release/libzenvex.so
tasks.withType<Test>().configureEach {
    systemProperty("java.library.path", rootProject.file("../rust/target/release").absolutePath)
}

// Ekran görüntüsü testleri: bellek bol olsun; ZX_TESTS ile (boşlukla ayrılmış kalıplar) yalnız bir parça çalışır
tasks.withType<Test>().configureEach {
    maxHeapSize = "3g"
    maxParallelForks = 2
    System.getenv("ZX_TESTS")?.split(" ")?.filter { it.isNotBlank() }?.forEach { p -> filter { includeTestsMatching(p) } }
}
