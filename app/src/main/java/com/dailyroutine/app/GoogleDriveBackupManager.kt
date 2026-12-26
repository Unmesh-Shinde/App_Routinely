package com.dailyroutine.app

import android.content.Context
import android.content.SharedPreferences
import androidx.room.withTransaction
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

data class DriveMealBackup(
    val fileId: String,
    val name: String,
    val modifiedTime: String,
    val sizeBytes: Long
)

private data class BackupPreferenceValue(
    val type: String,
    val stringValue: String? = null,
    val longValue: Long? = null,
    val floatValue: Float? = null,
    val booleanValue: Boolean? = null,
    val stringSetValue: List<String>? = null
)

private data class RoutinelyBackupArchive(
    val formatVersion: Int = 2,
    val exportedAt: String,
    val appVersion: String,
    val preferences: Map<String, Map<String, BackupPreferenceValue>>,
    val healthMetrics: List<DailyHealthMetricEntity>,
    val planRecords: List<PlanRecordEntity> = emptyList()
)

/** User-triggered, account-scoped backup. The payload is gzip-compressed and kept in Drive's
 * private appDataFolder, separate from Android Auto Backup and hidden from the Drive UI. */
class GoogleDriveBackupManager(
    private val context: Context,
    private val client: OkHttpClient = defaultClient(),
    private val driveApi: String = DRIVE_API,
    private val driveUploadApi: String = DRIVE_UPLOAD_API
) {
    private val gson = Gson()

    suspend fun createBackup(accessToken: String): DriveMealBackup = withContext(Dispatchers.IO) {
        val archive = snapshotArchive()
        val payload = gzip(gson.toJson(archive).toByteArray(Charsets.UTF_8))
        val fileName = "routinely-backup-${FILE_TIMESTAMP.format(Instant.now())}.json.gz"
        val existingBackups = findBackups(accessToken)
        val metadata = JSONObject()
            .put("name", fileName)
            .put("mimeType", "application/gzip")
            .put("appProperties", JSONObject().put("routinelyBackup", "v2"))
            .put("parents", org.json.JSONArray().put("appDataFolder"))
        val metadataPart = metadata.toString().toRequestBody(JSON_MEDIA_TYPE)
        val payloadPart = payload.toRequestBody(GZIP_MEDIA_TYPE)
        val multipart = okhttp3.MultipartBody.Builder("routinely-backup")
            .setType("multipart/related".toMediaType())
            .addPart(metadataPart)
            .addPart(payloadPart)
            .build()
        // Always upload a new snapshot so an interrupted write cannot destroy the previous backup.
        val request = Request.Builder()
            .url("$driveUploadApi/files?uploadType=multipart&fields=id,name,modifiedTime,size,appProperties")
            .header("Authorization", "Bearer $accessToken")
            .post(multipart)
            .build()
        val uploaded = client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw driveError("Could not upload the Drive backup", response.code, body)
            JSONObject(body)
        }
        val fileId = uploaded.optString("id").takeIf(String::isNotBlank)
            ?: throw IOException("Google Drive did not return a backup file ID.")
        // Keep the newest MAX_RETAINED_BACKUPS snapshots (including the one just uploaded).
        val staleBackups = existingBackups.drop((MAX_RETAINED_BACKUPS - 1).coerceAtLeast(0))
        staleBackups.forEach { old ->
            runCatching { deleteBackupQuietly(accessToken, old.fileId) }
        }
        DriveMealBackup(
            fileId = fileId,
            name = uploaded.optString("name", fileName),
            modifiedTime = uploaded.optString("modifiedTime", Instant.now().toString()),
            sizeBytes = uploaded.optString("size").toLongOrNull() ?: payload.size.toLong()
        )
    }

    private fun deleteBackupQuietly(accessToken: String, fileId: String) {
        val request = Request.Builder()
            .url("$driveApi/files/$fileId")
            .header("Authorization", "Bearer $accessToken")
            .delete()
            .build()
        client.newCall(request).execute().close()
    }

    suspend fun findBackups(accessToken: String): List<DriveMealBackup> = withContext(Dispatchers.IO) {
        val url = "$driveApi/files?spaces=appDataFolder&pageSize=100&orderBy=modifiedTime%20desc" +
            "&fields=files(id,name,modifiedTime,size,appProperties)"
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw driveError("Could not search Google Drive backups", response.code, body)
            val files = JSONObject(body).optJSONArray("files") ?: return@withContext emptyList()
            buildList {
                for (index in 0 until files.length()) {
                    val file = files.optJSONObject(index) ?: continue
                    val properties = file.optJSONObject("appProperties")
                    val name = file.optString("name")
                    if (!name.startsWith("routinely-backup-") || properties?.optString("routinelyBackup") !in setOf("v1", "v2")) continue
                    add(
                        DriveMealBackup(
                            fileId = file.optString("id"),
                            name = name,
                            modifiedTime = file.optString("modifiedTime"),
                            sizeBytes = file.optString("size").toLongOrNull() ?: 0L
                        )
                    )
                }
            }
        }
    }

    suspend fun restoreBackup(accessToken: String, backup: DriveMealBackup) = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("$driveApi/files/${backup.fileId}?alt=media")
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()
        val compressed = client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val body = response.body?.string().orEmpty()
                throw driveError("Could not download the selected backup", response.code, body)
            }
            val bodyStream = response.body?.byteStream() ?: throw IOException("Google Drive returned an empty backup.")
            bodyStream.use { readBytesWithLimit(it, MAX_COMPRESSED_BYTES, "Drive backup exceeds maximum allowed size.") }
        }
        val jsonBytes = GZIPInputStream(ByteArrayInputStream(compressed)).use { gzipStream ->
            readBytesWithLimit(gzipStream, MAX_DECOMPRESSED_BYTES, "Drive backup expands beyond maximum allowed size.")
        }
        val json = jsonBytes.toString(Charsets.UTF_8)
        val archiveType = object : TypeToken<RoutinelyBackupArchive>() {}.type
        val archive = runCatching { gson.fromJson<RoutinelyBackupArchive>(json, archiveType) }.getOrNull()
            ?: throw IOException("This Drive file is not a readable Routinely backup.")
        if (archive.formatVersion !in 1..2) throw IOException("This backup was made by a newer Routinely version.")

        val database = RoutinelyDatabase.getInstance(context)
        val planRecords = when {
            archive.formatVersion >= 2 -> archive.planRecords.orEmpty()
            else -> planRecordsFromLegacyArchive(archive.preferences)
        }
        val healthMetrics = archive.healthMetrics.orEmpty()
        // Update Room inside a transaction first so a DB failure never leaves prefs half-restored.
        val previousMetrics = database.dailyHealthMetricDao().getAllMetrics()
        val previousPlans = database.planRecordDao().getAll()
        database.withTransaction {
            database.dailyHealthMetricDao().replaceAll(healthMetrics)
            database.planRecordDao().replaceAll(planRecords)
        }
        try {
            restorePreferences(archive.preferences)
        } catch (error: Exception) {
            runCatching {
                database.withTransaction {
                    database.dailyHealthMetricDao().replaceAll(previousMetrics)
                    database.planRecordDao().replaceAll(previousPlans)
                }
            }
            throw error
        }
        PlanManager.invalidateSharedPlanCacheAfterRestore()
    }

    private fun readBytesWithLimit(
        input: java.io.InputStream,
        maxBytes: Long,
        errorMessage: String
    ): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > maxBytes) throw IOException(errorMessage)
            output.write(buffer, 0, read)
        }
        return output.toByteArray()
    }

    private suspend fun snapshotArchive(): RoutinelyBackupArchive {
        val preferenceNames = listOf(
            "health_data_pref",
            "user_prefs",
            "routine_progress_pref",
            WellnessScoreManager.PREFS_NAME,
            "reminders_pref"
        )
        val preferences = preferenceNames.associateWith { name ->
            encodePreferences(context.getSharedPreferences(name, Context.MODE_PRIVATE))
        }
        val healthMetrics = RoutinelyDatabase.getInstance(context).dailyHealthMetricDao().getAllMetrics()
        val planRecords = RoutinelyDatabase.getInstance(context).planRecordDao().getAll()
        return RoutinelyBackupArchive(
            exportedAt = Instant.now().toString(),
            appVersion = BuildConfig.VERSION_NAME,
            preferences = preferences,
            healthMetrics = healthMetrics,
            planRecords = planRecords
        )
    }

    private fun encodePreferences(prefs: SharedPreferences): Map<String, BackupPreferenceValue> =
        prefs.all.mapNotNull { (key, value) ->
            val encoded = when (value) {
                is String -> BackupPreferenceValue("string", stringValue = value)
                is Boolean -> BackupPreferenceValue("boolean", booleanValue = value)
                is Int -> BackupPreferenceValue("int", longValue = value.toLong())
                is Long -> BackupPreferenceValue("long", longValue = value)
                is Float -> BackupPreferenceValue("float", floatValue = value)
                is Set<*> -> BackupPreferenceValue("string_set", stringSetValue = value.filterIsInstance<String>().sorted())
                else -> null
            }
            encoded?.let { key to it }
        }.toMap()

    private fun restorePreferences(preferences: Map<String, Map<String, BackupPreferenceValue>>) {
        val allowedStores = setOf(
            "health_data_pref",
            "user_prefs",
            "routine_progress_pref",
            "wellness_score_pref",
            WellnessScoreManager.PREFS_NAME,
            "reminders_pref"
        )
        val snapshots = allowedStores
            .filter(preferences::containsKey)
            .associateWith { name -> encodePreferences(context.getSharedPreferences(name, Context.MODE_PRIVATE)) }

        try {
            preferences.filterKeys(allowedStores::contains).forEach { (name, values) ->
                val editor = context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear()
                values.forEach { (key, value) ->
                    when (value.type) {
                        "string" -> editor.putString(key, value.stringValue)
                        "boolean" -> editor.putBoolean(key, value.booleanValue ?: false)
                        "int" -> editor.putInt(key, value.longValue?.toInt() ?: 0)
                        "long" -> editor.putLong(key, value.longValue ?: 0L)
                        "float" -> editor.putFloat(key, value.floatValue ?: 0f)
                        "string_set" -> editor.putStringSet(key, value.stringSetValue?.toSet() ?: emptySet())
                    }
                }
                if (!editor.commit()) throw IOException("Could not restore local $name data.")
            }
        } catch (error: Exception) {
            snapshots.forEach { (name, previous) ->
                val editor = context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear()
                previous.forEach { (key, value) ->
                    when (value.type) {
                        "string" -> editor.putString(key, value.stringValue)
                        "boolean" -> editor.putBoolean(key, value.booleanValue ?: false)
                        "int" -> editor.putInt(key, value.longValue?.toInt() ?: 0)
                        "long" -> editor.putLong(key, value.longValue ?: 0L)
                        "float" -> editor.putFloat(key, value.floatValue ?: 0f)
                        "string_set" -> editor.putStringSet(key, value.stringSetValue?.toSet() ?: emptySet())
                    }
                }
                editor.commit()
            }
            throw error
        }
    }

    private fun planRecordsFromLegacyArchive(
        preferences: Map<String, Map<String, BackupPreferenceValue>>
    ): List<PlanRecordEntity> {
        val legacy = preferences["plans_pref"].orEmpty()
        fun string(key: String): String? = legacy[key]?.takeIf { it.type == "string" }?.stringValue
        val records = mutableListOf<PlanRecordEntity>()
        string("diet_calendar_data")?.let { json ->
            runCatching { gson.fromJson(json, DietPlan::class.java) }.getOrNull()?.dailyMeals.orEmpty()
                .forEach { (date, meals) -> meals.forEachIndexed { index, meal ->
                    records += PlanRecordEntity("meal|$date|${meal.id}", "meal", date, index, gson.toJson(meal))
                } }
        }
        string("workout_calendar_data")?.let { json ->
            runCatching { gson.fromJson(json, WorkoutPlan::class.java) }.getOrNull()?.dailyExercises.orEmpty()
                .forEach { (date, exercises) -> exercises.forEachIndexed { index, exercise ->
                    records += PlanRecordEntity("workout|$date|${exercise.id}", "workout", date, index, gson.toJson(exercise))
                } }
        }
        string("meal_templates")?.let { json ->
            val type = object : TypeToken<List<MealTemplate>>() {}.type
            runCatching { gson.fromJson<List<MealTemplate>>(json, type).orEmpty() }.getOrDefault(emptyList())
                .forEachIndexed { index, template -> records += PlanRecordEntity("meal_template|${template.id}", "meal_template", null, index, gson.toJson(template)) }
        }
        string("applied_meal_template_ranges")?.let { json ->
            val type = object : TypeToken<List<AppliedTemplateRange>>() {}.type
            runCatching { gson.fromJson<List<AppliedTemplateRange>>(json, type).orEmpty() }.getOrDefault(emptyList())
                .forEachIndexed { index, range ->
                    val key = "meal_template_range|${range.templateId}|${range.startDate}|${range.endDate}"
                    records += PlanRecordEntity(key, "meal_template_range", range.startDate, index, gson.toJson(range))
                }
        }
        string("applied_workout_template_ranges")?.let { json ->
            val type = object : TypeToken<List<AppliedTemplateRange>>() {}.type
            runCatching { gson.fromJson<List<AppliedTemplateRange>>(json, type).orEmpty() }.getOrDefault(emptyList())
                .forEachIndexed { index, range ->
                    val key = "workout_template_range|${range.templateId}|${range.startDate}|${range.endDate}"
                    records += PlanRecordEntity(key, "workout_template_range", range.startDate, index, gson.toJson(range))
                }
        }
        string("unsynced_meal_drafts")?.let { json ->
            val type = object : TypeToken<Map<String, List<Meal>>>() {}.type
            runCatching { gson.fromJson<Map<String, List<Meal>>>(json, type).orEmpty() }.getOrDefault(emptyMap())
                .forEach { (date, meals) -> meals.forEachIndexed { index, meal ->
                    records += PlanRecordEntity("meal|$date|${meal.id}", "meal", date, 10_000 + index, gson.toJson(meal))
                } }
        }
        string("workout_templates")?.let { json ->
            val type = object : TypeToken<List<WorkoutTemplate>>() {}.type
            runCatching { gson.fromJson<List<WorkoutTemplate>>(json, type).orEmpty() }.getOrDefault(emptyList())
                .forEachIndexed { index, template -> records += PlanRecordEntity("workout_template|${template.id}", "workout_template", null, index, gson.toJson(template)) }
        }
        return records
    }

    private fun gzip(input: ByteArray): ByteArray = ByteArrayOutputStream().use { output ->
        GZIPOutputStream(output).use { it.write(input) }
        output.toByteArray()
    }

    private fun driveError(action: String, status: Int, responseBody: String): IOException {
        val detail = runCatching { JSONObject(responseBody).optJSONObject("error")?.optString("message") }.getOrNull()
        return IOException(if (detail.isNullOrBlank()) "$action (HTTP $status)." else "$action: $detail")
    }

    companion object {
        const val DRIVE_APPDATA_SCOPE = "https://www.googleapis.com/auth/drive.appdata"
        private const val DRIVE_API = "https://www.googleapis.com/drive/v3"
        private const val DRIVE_UPLOAD_API = "https://www.googleapis.com/upload/drive/v3"
        private const val MAX_COMPRESSED_BYTES = 25L * 1024L * 1024L
        private const val MAX_DECOMPRESSED_BYTES = 64L * 1024L * 1024L
        private const val MAX_RETAINED_BACKUPS = 2
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val GZIP_MEDIA_TYPE = "application/gzip".toMediaType()
        private val FILE_TIMESTAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.US)
            .withZone(ZoneId.of("UTC"))

        private fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(45, TimeUnit.SECONDS)
            .callTimeout(60, TimeUnit.SECONDS)
            .build()
    }
}
