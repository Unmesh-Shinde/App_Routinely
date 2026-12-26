# Preserve generic signatures, inner classes, and crash stack trace line numbers.
-keepattributes Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Gson reflection support.
-keepclassmembers,allowobfuscation class * {
    @com.google.gson.annotations.SerializedName <fields>;
}
-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * extends com.google.gson.reflect.TypeToken

# App models serialized with Gson (plans, templates, nutrition cache, reminders, sync logs, Drive backup DTOs).
-keep class com.dailyroutine.app.PlannableItem { *; }
-keep class com.dailyroutine.app.PlannableTemplate { *; }
-keep class com.dailyroutine.app.MealNutritionInfo { *; }
-keep class com.dailyroutine.app.Meal { *; }
-keep class com.dailyroutine.app.DietPlan { *; }
-keep class com.dailyroutine.app.MealTemplate { *; }
-keep class com.dailyroutine.app.AppliedTemplateRange { *; }
-keep class com.dailyroutine.app.Exercise { *; }
-keep class com.dailyroutine.app.WorkoutPlan { *; }
-keep class com.dailyroutine.app.WorkoutTemplate { *; }
-keep class com.dailyroutine.app.ReminderType { *; }
-keep class com.dailyroutine.app.Reminder { *; }
-keep class com.dailyroutine.app.SyncEntry { *; }
-keep class com.dailyroutine.app.DriveMealBackup { *; }
-keep class com.dailyroutine.app.BackupPreferenceValue { *; }
-keep class com.dailyroutine.app.RoutinelyBackupArchive { *; }

# Room entities serialized into Drive backups.
-keep class com.dailyroutine.app.DailyHealthMetricEntity { *; }
-keep class com.dailyroutine.app.PlanRecordEntity { *; }
