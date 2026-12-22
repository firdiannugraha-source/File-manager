# Keep rules untuk library arsip & SVG jika suatu saat isMinifyEnabled diaktifkan ke true
-keep class net.lingala.zip4j.** { *; }
-keep class org.apache.commons.compress.** { *; }
-keep class org.tukaani.xz.** { *; }
-keep class com.github.junrar.** { *; }
-keep class com.caverock.androidsvg.** { *; }
-dontwarn org.apache.commons.compress.**
-dontwarn com.github.junrar.**
-dontwarn com.caverock.androidsvg.**
