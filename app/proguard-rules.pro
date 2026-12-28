# Keep Kotlinx Serialization generated serializers if R8/ProGuard is enabled later.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.SerializationKt
