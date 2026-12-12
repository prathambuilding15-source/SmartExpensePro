# SQLCipher
-keep class net.zetetic.database.** { *; }
# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class com.smartexpense.pro.** { *** Companion; }
-keepclasseswithmembers class com.smartexpense.pro.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.smartexpense.pro.**$$serializer { *; }

# Strip all logging from release builds (no data in logcat)
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
    public static int e(...);
}
# Entities and the backup payload are (de)serialised by kotlinx.serialization
-keep class com.smartexpense.pro.data.db.** { *; }
-keep class com.smartexpense.pro.backup.BackupPayload { *; }
-keepattributes Signature
