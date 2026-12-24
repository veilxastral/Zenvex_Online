import java.security.KeyStore
import java.security.MessageDigest
import java.util.Properties

plugins {
    id("com.android.application") version "9.5.3"
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0"
    // emülatörsüz ekran görüntüsü testleri: gradle recordPaparazziDebug
    id("app.cash.paparazzi") version "2.0.0-alpha06"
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

/** 64 ve 32 bit telefonlar (arm64-v8a, armeabi-v7a), 64 ve 32 bit emülatörler (x86_64, x86) */
val targets = (System.getenv("RUST_ANDROID_TARGETS") ?: "arm64-v8a,armeabi-v7a,x86_64,x86").split(",").map { it.trim() }

val nativeDir = layout.buildDirectory.dir("Native").get().asFile

val backendProps = Properties().apply { rootProject.file("../Backend.properties").inputStream().use { load(it) } }
fun backend(k: String): String = (signEnv(k) ?: backendProps.getProperty(k).orEmpty()).trim().replace("\"", "")

android {
    namespace = "com.zenvex.online"
    // Android 7.0 (API 24) ile Android 17 (API 37) arası
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    buildToolsVersion = "37.0.0"
    ndkVersion = "30.0.16248370"

    defaultConfig {
        applicationId = "com.zenvex.online"
        minSdk = 24
        targetSdk = 37
        versionCode = (System.getenv("VERSION_CODE") ?: "1").toInt()
        versionName = System.getenv("VERSION_NAME") ?: "0.6.0"
        ndk { abiFilters += targets }
        // Arka uç adresleri tek yerde: depo kökündeki Backend.properties. Ortam değişkeni varsa o kazanır.
        buildConfigField("boolean", "ONLINE", "${backend("ONLINE") == "true"}")
        buildConfigField("String", "SB_URL", "\"${backend("SB_URL")}\"")
        // Google ile giriş: OAuth "Web application" istemci kimliği
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"${backend("GOOGLE_WEB_CLIENT_ID")}\"")
        buildConfigField("String", "SB_KEY", "\"${backend("SB_KEY")}\"")
        buildConfigField("String", "LEGAL_URL", "\"${backend("LEGAL_URL").ifEmpty { backend("SB_URL") + "/functions/v1/zx-legal" }}\"")
    }

    signingConfigs {
        // İmza anahtarı ve şifresi depoda TUTULMAZ. Üç durum:
        //  - ZENVEX_STORE_FILE: mağaza anahtarı (GitHub Secrets, Documents/Technical_Guide.md)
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
            // uygulama yalnız kendi derlemesinin imzasını kabul eder (Device.kt, Integrity)
            buildConfigField("String", "CERT_SHA256", "\"${certSha256(test)}\"")
        }
        getByName("release") {
            // R8: kod küçültme + karartma (tersine mühendisliği zorlaştırır, APK küçülür)
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "Shrink_Rules.pro")
            val sign = signingConfigs.findByName("store") ?: test
            signingConfig = sign
            // Play Uygulama İmzalama açıksa telefondaki imza Google'ınkidir: ZENVEX_PLAY_CERT_SHA256 (Play Console → Uygulama bütünlüğü)
            val certs = listOf(certSha256(sign), signEnv("ZENVEX_PLAY_CERT_SHA256").orEmpty().replace(":", "").uppercase()).filter { it.isNotEmpty() }
            buildConfigField("String", "CERT_SHA256", "\"${certs.joinToString(",")}\"")
        }
    }

    compileOptions {
        // java.time Android 8'de geldi; Android 7 için kütüphaneyle birlikte gelir
        isCoreLibraryDesugaringEnabled = true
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
    sourceSets {
        getByName("main") {
            manifest.srcFile("Main/AndroidManifest.xml")
            kotlin.directories.apply { clear(); addAll(listOf("Main/Kotlin")) }
            assets.directories.apply { clear(); addAll(listOf("Main/Assets")) }
            res.directories.apply { clear(); addAll(listOf("Main/Resources")) }
            jniLibs.directories.apply { clear(); addAll(listOf(nativeDir.path)) }
        }
        getByName("debug") {
            kotlin.directories.apply { clear(); addAll(listOf("Debug/Kotlin")) }
            assets.directories.apply { clear(); addAll(listOf("Debug/Assets")) }
            res.directories.apply { clear(); addAll(listOf("Debug/Resources")) }
        }
        getByName("release") { kotlin.directories.apply { clear(); addAll(listOf("Release/Kotlin")) } }
        getByName("test") {
            kotlin.directories.apply { clear(); addAll(listOf("Test/Kotlin")) }
            resources.directories.apply { clear(); addAll(listOf("Test/Resources", "build/Samples")) }
        }
    }
    lint {
        // en eski sürümde bulunmayan bir çağrı derlemeyi durdurur
        checkOnly += listOf("NewApi", "InlinedApi")
        abortOnError = true
        checkReleaseBuilds = false
        textReport = true
        textOutput = file("stdout")
    }
}

// yayın derlemesinde künye/aydınlatma bilgileri doldurulmamışsa uyar (mağazaya bu hâliyle çıkılmamalı)
val legalJson = file("Main/Assets/Legal_Texts.json")
tasks.matching { it.name == "preReleaseBuild" }.configureEach {
    doFirst {
        if (Regex("\"[A-Z_]+\": \"(\\[DOLDURULACAK[^\"]*)?\"").containsMatchIn(legalJson.readText())) logger.warn("UYARI: Legal_Texts.json içinde boş künye alanları var (sayfalarda gizlenir); mağaza yayınından önce doldurun.")
    }
}

// Rust kütüphanesi (libzenvex.so) cargo-ndk ile derlenir
val rustDir = rootProject.file("../Rust")
val cargoBuild = tasks.register<Exec>("cargoBuild") {
    group = "rust"
    description = "Rust çekirdeğini Android için derler"
    workingDir = rustDir
    val args = mutableListOf("cargo", "ndk", "--platform", "24")
    targets.forEach { args += listOf("-t", it) }
    args += listOf("-o", nativeDir.absolutePath, "build", "--release", "-p", "zenvex_jni")
    // deneme APK'sı: oyuncu gibi oynayan bot kütüphaneye girer; yayın derlemesinde bu değişken yoktur
    if (System.getenv("ZX_OYUNCU") == "1") args += listOf("--features", "oyuncu")
    commandLine(args)
    inputs.files(fileTree(rustDir) { exclude("target") })
    inputs.property("args", args)
    outputs.dir(nativeDir)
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
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")
    implementation("com.android.billingclient:billing:9.2.1")
    implementation("androidx.credentials:credentials:1.6.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.6.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.2.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20260814")
    val composeBom = platform("androidx.compose:compose-bom:2026.12.00")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.20.0")
    implementation("androidx.work:work-runtime-ktx:2.12.0")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("com.squareup.okhttp3:okhttp:5.5.1")
}

// Testler: Rust çekirdeği bilgisayar için derlenmiş hâliyle yüklenir (cd Rust && cargo build -p zenvex_jni --release).
// ZX_TESTS ile (boşlukla ayrılmış kalıplar) yalnız bir parça çalışır.
tasks.withType<Test>().configureEach {
    systemProperty("java.library.path", rustDir.resolve("target/release").absolutePath)
    maxHeapSize = "3g"
    maxParallelForks = 2
    System.getenv("ZX_TESTS")?.split(" ")?.filter { it.isNotBlank() }?.forEach { p -> filter { includeTestsMatching(p) } }
}
