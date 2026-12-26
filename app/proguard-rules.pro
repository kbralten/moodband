# Moodband R8 / ProGuard rules
-keepattributes Signature,*Annotation*
-keep class ca.bralten.moodband.data.local.** { *; }
-keep class ca.bralten.moodband.data.exchange.** { *; }
-keep class ca.bralten.moodband.domain.model.** { *; }
-dontwarn androidx.health.connect.client.**
