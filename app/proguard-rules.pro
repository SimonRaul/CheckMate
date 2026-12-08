# kotlinx.serialization: keep generated serializers for @Serializable DTOs
-keepattributes *Annotation*, InnerClasses
-keepclassmembers @kotlinx.serialization.Serializable class com.checkmate.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.checkmate.**$$serializer { *; }
