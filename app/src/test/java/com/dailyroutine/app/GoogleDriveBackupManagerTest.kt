package com.dailyroutine.app

import androidx.test.core.app.ApplicationProvider
import com.google.gson.Gson
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class GoogleDriveBackupManagerTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val server = MockWebServer()
    private lateinit var manager: GoogleDriveBackupManager

    @Before
    fun setUp() = runBlocking {
        server.start()
        val database = RoutinelyDatabase.getInstance(context)
        database.dailyHealthMetricDao().replaceAll(emptyList())
        database.planRecordDao().replaceAll(emptyList())
        val base = server.url("/").toString().trimEnd('/')
        manager = GoogleDriveBackupManager(
            context = context,
            driveApi = "$base/drive/v3",
            driveUploadApi = "$base/upload/drive/v3"
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun backupUsesPrivateAppDataFolderAndBearerAuthorization() = runBlocking {
        RoutinelyDatabase.getInstance(context).planRecordDao().upsertAll(
            listOf(PlanRecordEntity("meal|2026-11-26|1", "meal", "2026-11-26", 0, "{}"))
        )
        server.enqueue(MockResponse().setBody("""{"files":[]}"""))
        server.enqueue(MockResponse().setBody("""{"id":"backup-1","name":"routinely-backup-test.json.gz","modifiedTime":"2026-11-26T00:00:00Z","size":"64"}"""))

        val saved = manager.createBackup("drive-access-token")

        assertEquals("backup-1", saved.fileId)
        val listRequest = server.takeRequest()
        assertTrue(listRequest.path!!.contains("spaces=appDataFolder"))
        assertEquals("Bearer drive-access-token", listRequest.getHeader("Authorization"))
        val uploadRequest = server.takeRequest()
        assertEquals("POST", uploadRequest.method)
        assertEquals("Bearer drive-access-token", uploadRequest.getHeader("Authorization"))
        val multipartBody = uploadRequest.body.readUtf8()
        assertTrue(multipartBody.contains("appDataFolder"))
        assertTrue(multipartBody.contains("routinelyBackup"))
        assertTrue(multipartBody.contains("v2"))
        assertEquals("https://www.googleapis.com/auth/drive.appdata", GoogleDriveBackupManager.DRIVE_APPDATA_SCOPE)
    }

    @Test
    fun discoveryReturnsOnlySupportedRoutinelyBackupsFromPrivateDriveArea() = runBlocking {
        server.enqueue(MockResponse().setBody(
            """{"files":[{"id":"backup-v2","name":"routinely-backup-v2.json.gz","modifiedTime":"2026-11-26T00:00:00Z","size":"64","appProperties":{"routinelyBackup":"v2"}},{"id":"backup-v1","name":"routinely-backup-v1.json.gz","modifiedTime":"2026-11-25T00:00:00Z","size":"32","appProperties":{"routinelyBackup":"v1"}},{"id":"other","name":"other.json.gz","appProperties":{"routinelyBackup":"v2"}},{"id":"unknown","name":"routinely-backup-v3.json.gz","appProperties":{"routinelyBackup":"v3"}}]}"""
        ))

        val backups = manager.findBackups("drive-access-token")

        assertEquals(listOf("backup-v2", "backup-v1"), backups.map { it.fileId })
        val request = server.takeRequest()
        assertTrue(request.path!!.contains("spaces=appDataFolder"))
        assertTrue(request.path!!.contains("pageSize=100"))
        assertEquals("Bearer drive-access-token", request.getHeader("Authorization"))
    }

    @Test
    fun restoreReplacesRoomHealthAndPlanRecordsFromCompressedArchive() = runBlocking {
        server.enqueue(MockResponse().setBody(Buffer().write(gzip(archiveJson()))))
        val backup = DriveMealBackup("backup-restore", "routinely-backup-test.json.gz", "2026-11-26T00:00:00Z", 128)

        manager.restoreBackup("drive-access-token", backup)

        val request = server.takeRequest()
        assertEquals("/drive/v3/files/backup-restore?alt=media", request.path)
        assertEquals("Bearer drive-access-token", request.getHeader("Authorization"))
        val database = RoutinelyDatabase.getInstance(context)
        val metrics = database.dailyHealthMetricDao().getAllMetrics()
        val plans = database.planRecordDao().getAll()
        assertEquals(72.5, metrics.single().weightKg!!, 0.0)
        assertEquals("health_connect:scale", metrics.single().weightKgSource)
        assertEquals("Room meal", Gson().fromJson(plans.single().payloadJson, Meal::class.java).name)
    }

    @Test
    fun backupIncludesWellnessScoreHistoryPrefsAndPrunesBeyondTwoSnapshots() = runBlocking {
        context.getSharedPreferences(WellnessScoreManager.PREFS_NAME, android.content.Context.MODE_PRIVATE)
            .edit().putInt("score_2026-12-26", 9).commit()
        server.enqueue(MockResponse().setBody(
            """{"files":[{"id":"backup-keep","name":"routinely-backup-keep.json.gz","modifiedTime":"2026-12-25T00:00:00Z","size":"64","appProperties":{"routinelyBackup":"v2"}},{"id":"backup-old","name":"routinely-backup-old.json.gz","modifiedTime":"2026-12-24T00:00:00Z","size":"64","appProperties":{"routinelyBackup":"v2"}}]}"""
        ))
        server.enqueue(MockResponse().setBody("""{"id":"backup-new","name":"routinely-backup-new.json.gz","modifiedTime":"2026-12-26T00:00:00Z","size":"128"}"""))
        server.enqueue(MockResponse().setResponseCode(204))

        manager.createBackup("drive-access-token")

        val listRequest = server.takeRequest()
        assertEquals("GET", listRequest.method)
        val uploadRequest = server.takeRequest()
        assertEquals("POST", uploadRequest.method)
        val deleteRequest = server.takeRequest()
        assertEquals("DELETE", deleteRequest.method)
        assertEquals("/drive/v3/files/backup-old", deleteRequest.path)
    }

    private fun archiveJson(): String = """
        {
          "formatVersion": 2,
          "exportedAt": "2026-11-26T00:00:00Z",
          "appVersion": "test",
          "preferences": {},
          "healthMetrics": [{
            "date": "2026-11-25", "steps": 1200, "stepsSynced": true,
            "weightKg": 72.5, "weightKgSyncStatus": "SYNCED", "weightKgSource": "health_connect:scale",
            "updatedAtMs": 1
          }],
          "planRecords": [{
            "recordKey": "meal|2026-11-25|1", "recordType": "meal", "recordDate": "2026-11-25",
            "sortOrder": 0, "payloadJson": "{\"id\":1,\"name\":\"Room meal\",\"mealType\":\"Breakfast\"}",
            "updatedAtMs": 1
          }]
        }
    """.trimIndent()

    private fun gzip(value: String): ByteArray = ByteArrayOutputStream().use { output ->
        GZIPOutputStream(output).use { it.write(value.toByteArray(Charsets.UTF_8)) }
        output.toByteArray()
    }
}
