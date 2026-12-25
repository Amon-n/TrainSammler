# TrainSammler Android ProGuard / R8 Rules
# kotlinx.serialization und Room bringen eigene Consumer-ProGuard-Regeln mit.
# Explizite Keep-Regeln fuer Backup-DTOs folgen in WP7.

-keepattributes *Annotation*,InnerClasses,Signature

# Navigation Compose Type-Safe Routes (@Serializable)
-keepclassmembers,includedescriptorclasses class de.amon.trainsammler.navigation.** {
    public static *** INSTANCE;
    public *** serializer();
}

# Room Database Konstruktoren und Entitaeten
-keep class * extends androidx.room.RoomDatabase {
    <init>();
}
-keep class de.amon.trainsammler.data.local.entity.** { *; }
