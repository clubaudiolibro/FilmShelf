# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keep,includedescriptorclasses class it.clubaudiolibro.filmshelf.**$$serializer { *; }
-keepclassmembers class it.clubaudiolibro.filmshelf.** {
    *** Companion;
}
-keepclasseswithmembers class it.clubaudiolibro.filmshelf.** {
    kotlinx.serialization.KSerializer serializer(...);
}
