# WatchAnki Wear OS R8 / ProGuard Rules

# Anki official Rust backend JNI bridge
-keep class net.ankiweb.rsdroid.** { *; }
-keep interface net.ankiweb.rsdroid.** { *; }

# Anki protobuf generated messages
-keep class anki.** { *; }
-keepclassmembers class * extends com.google.protobuf.GeneratedMessageLite {
    <fields>;
    <methods>;
}

# Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.watchanki.**$$serializer { *; }
-keepclassmembers class com.watchanki.** {
    *** Companion;
}
-keepclasseswithmembers class com.watchanki.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Wear OS entry points, services, and workers
-keep class com.watchanki.wear.WatchAnkiApplication { *; }
-keep class com.watchanki.wear.MainActivity { *; }
-keep class com.watchanki.wear.data.companion.WatchWearListenerService { *; }
-keep class com.watchanki.wear.tile.AnkiDeckTileService { *; }
-keep class com.watchanki.wear.complication.AnkiComplicationService { *; }
-keep class com.watchanki.wear.data.standalone.AnkiSyncWorker { *; }

# Avoid R8 failures on optional desktop/compile-only annotations
-dontwarn java.lang.instrument.**
-dontwarn javax.annotation.**
-dontwarn org.codehaus.mojo.animal_sniffer.**
-dontwarn sun.misc.Unsafe
