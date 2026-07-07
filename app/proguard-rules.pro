# Firebase
-keepattributes Signature
-keepattributes *Annotation*
-keep class com.google.firebase.** { *; }
-dontwarn com.google.firebase.**

# Kotlin
-keepattributes InnerClasses
-keep class kotlin.** { *; }
-keep class kotlinx.coroutines.** { *; }
-dontwarn kotlinx.coroutines.**

# Data models (jangan di-obfuscate — Firestore perlu deserialize)
-keep class com.attendance.app.model.** { *; }
