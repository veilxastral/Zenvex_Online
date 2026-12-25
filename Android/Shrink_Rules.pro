# Zenvex Online R8 kuralları
# Rust kütüphanesi Native nesnesindeki yöntemleri adlarıyla bulur
-keep class com.zenvex.online.game.Native { *; }
-keepclasseswithmembernames class * { native <methods>; }
# hata raporlarında satır numaraları
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
