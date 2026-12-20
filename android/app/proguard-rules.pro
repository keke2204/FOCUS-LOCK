-keep class com.focuslock.core.database.entity.** { *; }
-keep class com.focuslock.core.database.repository.FocusLockExportPayload { *; }
-keepclassmembers class * {
    @kotlinx.serialization.Serializable <fields>;
}
