# kotlinx.serialization: keep generated serializers for the saved game state.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class com.choicky.core.** {
    *** Companion;
}
-keepclasseswithmembers class com.choicky.core.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.choicky.core.**$$serializer { *; }
