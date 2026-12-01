# ArrowFlow release ProGuard / R8 rules
-keepclassmembers class * {
    @androidx.annotation.Keep <methods>;
}
