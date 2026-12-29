# Keep rules untuk library arsip & SVG jika suatu saat isMinifyEnabled diaktifkan ke true
-keep class net.lingala.zip4j.** { *; }
-keep class org.apache.commons.compress.** { *; }
-keep class org.tukaani.xz.** { *; }
-keep class com.github.junrar.** { *; }
-keep class com.caverock.androidsvg.** { *; }
-dontwarn org.apache.commons.compress.**
-dontwarn com.github.junrar.**
-dontwarn com.caverock.androidsvg.**

# Google Sign-In / Drive API
-keep class com.google.android.gms.auth.** { *; }
-keep class com.google.android.gms.common.** { *; }

# SMB Client (jcifs-ng & BouncyCastle)
-keep class jcifs.** { *; }
-keep class org.bouncycastle.** { *; }
-dontwarn jcifs.**
-dontwarn org.bouncycastle.**
-dontwarn org.slf4j.**

# FTP Client (commons-net) & Shizuku
-keep class org.apache.commons.net.** { *; }
-keep class rikka.shizuku.** { *; }
-dontwarn org.apache.commons.net.**
