# Reglas básicas para Room y Kotlin Serialization en Release
-keepattributes *Annotation*
-keepclassmembers class * {
    @kotlinx.serialization.* <fields>;
}
-keep class androidx.room.** { *; }
