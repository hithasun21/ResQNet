# ResQNet ProGuard rules
-keep class com.resqnet.models.** { *; }
-keep class com.resqnet.api.dto.** { *; }
-keepclassmembers class * {
    @com.squareup.moshi.FromJson <methods>;
    @com.squareup.moshi.ToJson <methods>;
}
