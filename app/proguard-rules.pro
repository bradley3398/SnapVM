# SnapVM Studio Release R8 / ProGuard Rules

# Preserve source file and line numbers for readable crash diagnostics
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod

# Keep MainActivity and QemuForegroundService entry points
-keep class com.example.MainActivity { *; }
-keep class com.example.service.QemuForegroundService { *; }
-keep class com.example.service.** { *; }

# Keep custom SurfaceView display renderer
-keep class com.example.ui.components.NativeDisplaySurfaceView { *; }

# Keep Room entities, DAOs, database, and generated implementations
-keep class com.example.data.** { *; }
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-keepclassmembers class * extends androidx.room.RoomDatabase {
    <init>(...);
}

# Keep VM config models, QMP JSON models, SnapVM/CVBI archive importers, and virtualization engines
-keep class com.example.engine.** { *; }
-keep class com.example.viewmodel.VmPerformanceTier { *; }
-keep class com.example.viewmodel.PickedSafFile { *; }
-keep class com.example.viewmodel.AppTab { *; }
-keep class com.example.viewmodel.ResolutionScalingMode { *; }
-keep class com.example.viewmodel.CursorInputMode { *; }
-keep class com.example.ui.theme.OsVisualTheme { *; }

# Keep Android org.json and OkHttp / Kotlin Coroutines reflection targets
-keep class org.json.** { *; }
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Preserve Kotlin metadata and enum values/valueOf
-keep class kotlin.Metadata { *; }
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
