# SQLCipher
-keep class net.zetetic.database.** { *; }
# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class com.smartexpense.pro.** { *** Companion; }
-keepclasseswithmembers class com.smartexpense.pro.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.smartexpense.pro.**$$serializer { *; }
