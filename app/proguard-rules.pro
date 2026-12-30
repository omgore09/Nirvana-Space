# Keep Kotlin/generic metadata & line numbers for crash reports
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable

# Preserve enum names used for DataStore persistence via .name / enumValueOf
-keepclassmembers enum com.omgore.nirvanaspace.core.database.* {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Preserve manifest-registered Services & Receivers
-keep class * extends android.app.Service { <init>(); }
-keep class * extends android.content.BroadcastReceiver { <init>(); }
