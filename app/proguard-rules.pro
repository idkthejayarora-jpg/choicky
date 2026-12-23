# Crash reports with line numbers; mapping.txt, kept with each CI build, turns the names back.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# kotlinx.serialization: the generated serializers for what goes to and from the server.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class com.choicky.core.** {
    *** Companion;
}
-keepclasseswithmembers class com.choicky.core.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.choicky.core.**$$serializer { *; }
