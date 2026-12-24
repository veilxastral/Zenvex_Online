# Zenvex Online R8 kuralları
# Rust kütüphanesi Native nesnesindeki yöntemleri adlarıyla bulur
-keep class com.zenvex.online.game.Native { *; }
-keepclasseswithmembernames class * { native <methods>; }
# Google ile giriş (Credential Manager)
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }
-dontwarn com.google.android.libraries.identity.googleid.**
# hata raporlarında satır numaraları
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
