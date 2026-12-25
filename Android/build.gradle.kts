import java.security.KeyStore
import java.security.MessageDigest
import java.util.Properties

plugins {
    id("com.android.application") version "9.5.3"
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0"
}

fun signEnv(k: String): String? = System.getenv(k)?.takeIf { it.isNotBlank() }

/** İmza anahtarının sertifika parmak izi (SHA-256, büyük harf). Anahtar henüz yoksa boş. */
fun certSha256(c: com.android.build.api.dsl.ApkSigningConfig): String {
    val f = c.storeFile?.takeIf { it.exists() } ?: return ""
    val pw = c.storePassword?.toCharArray()
    val cert = KeyStore.getInstance("PKCS12").apply { f.inputStream().use { load(it, pw) } }.getCertificate(c.keyAlias) ?: return ""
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
        buildConfigField("String", "SERVER_URL", "\"${backend("SERVER_URL").trimEnd('/')}\"")
    }

    // İmza: Zenvex_Online.p12 (takma ad "zenvex"). Dosya ve şifre depoda durmaz; GitHub gizli değerlerinden gelir
    // (Documents/Technical_Guide.md). Anahtar yoksa derleme imzasız çıkar ve telefona kurulmaz.
    signingConfigs {
        signEnv("KEYSTORE_FILE")?.let { f ->
            create("zenvex") {
                storeFile = file(f)
                storeType = "PKCS12"
                storePassword = signEnv("KEYSTORE_PASSWORD")
                keyAlias = "zenvex"
                keyPassword = signEnv("KEYSTORE_PASSWORD")
                enableV1Signing = false
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        getByName("release") {
            // R8: kod küçültme + karartma (tersine mühendisliği zorlaştırır, APK küçülür)
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "Shrink_Rules.pro")
            val sign = signingConfigs.findByName("zenvex")
            signingConfig = sign
            // uygulama yalnız kendi imzasını kabul eder (Device.kt, Integrity)
            buildConfigField("String", "CERT_SHA256", "\"${sign?.let(::certSha256).orEmpty()}\"")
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
    }
    lint {
        // en eski sürümde bulunmayan bir çağrı derlemeyi durdurur
        checkOnly += listOf("NewApi", "InlinedApi")
        abortOnError = true
        textReport = true
        textOutput = file("stdout")
    }
}

// yalnız yayın derlemesi vardır
androidComponents {
    beforeVariants(selector().withBuildType("debug")) { it.enable = false }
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
