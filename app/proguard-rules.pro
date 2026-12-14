# Razdeli domain serialization & CRDT models
-keep class com.razdeli.domain.** { *; }
-keep class com.razdeli.app.data.RazdeliShareFileEnvelope** { *; }
-keep class com.razdeli.app.sync.** { *; }

# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.razdeli.**$$serializer { *; }
-keepclassmembers class com.razdeli.** { *** Companion; }
-keepclasseswithmembers class com.razdeli.** { kotlinx.serialization.KSerializer serializer(...); }

# Google LiteRT-LM & LiteRT native JNI callbacks
-keep class com.google.ai.edge.litertlm.** { *; }
-keep class com.google.ai.edge.litert.** { *; }
-dontwarn com.google.ai.edge.litertlm.**

# ONNX Runtime JNI
-keep class ai.onnxruntime.** { *; }
-dontwarn ai.onnxruntime.**

# ML Kit, Nearby & transitive WorkManager/Room
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.nearby.** { *; }
-keep class androidx.work.** { *; }
-keep class * extends androidx.room.RoomDatabase
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-dontwarn com.google.mlkit.**
-dontwarn kotlin.reflect.**
