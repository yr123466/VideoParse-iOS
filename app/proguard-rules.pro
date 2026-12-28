# Moshi codegen, Retrofit generics and Room use reflection at the boundary.
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*
-keep @com.squareup.moshi.JsonClass class com.example.** { *; }
-keep class com.example.**JsonAdapter { *; }
-keep interface com.example.data.remote.**Api { *; }
-keep class com.example.data.local.AppDatabase_Impl { *; }
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
