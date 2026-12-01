# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers @kotlinx.serialization.Serializable class ** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class ch.rolfwalker.hockey.**$$serializer { *; }
-keepclassmembers class ch.rolfwalker.hockey.** {
    *** Companion;
}
-dontwarn org.slf4j.**
