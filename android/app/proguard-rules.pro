# TrainSammler Android ProGuard / R8 Rules
# kotlinx.serialization bringt eigene Consumer-ProGuard-Regeln mit.
# Explizite Keep-Regeln fuer zukuenftige Room-/Backup-DTOs folgen ab WP5/WP7.

-keepattributes *Annotation*,InnerClasses,Signature

# Navigation Compose Type-Safe Routes (@Serializable)
-keepclassmembers,includedescriptorclasses class de.amon.trainsammler.navigation.** {
    public static *** INSTANCE;
    public *** serializer();
}
