package com.dailyroutine.app

import android.content.Context
import android.content.Intent
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.*
import androidx.work.ListenableWorker.Result
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.*

class HealthSyncManager(private val context: Context) {

    suspend fun performSync(
        hcm: IHealthConnectManager,
        syncMode: String,
        historyStartOffset: Int = 0,
        isBackgroundSync: Boolean = false
    ): Result = HealthSyncCoordinator.withLock {
        performSyncLocked(hcm, syncMode, historyStartOffset, isBackgroundSync)
    }

    private suspend fun performSyncLocked(
        hcm: IHealthConnectManager,
        syncMode: String,
        historyStartOffset: Int,
        isBackgroundSync: Boolean
    ): Result {
        val hdm = HealthDataManager(context)
        val healthConnectConnected = hdm.isConnected()

        val roomWriter = HealthMetricsRoomWriter(context)
        val healthSourceIdentity = HealthDataManager.HEALTH_CONNECT_ALL_ORIGINS_SOURCE
        val healthConnectSourceChanged = !hdm.hasSyncedHealthConnectSource(healthSourceIdentity)
        val isFullHistorySync = syncMode == HealthSyncWorker.SYNC_MODE_HISTORY ||
            syncMode == HealthSyncWorker.SYNC_MODE_ALL
        val shouldSyncHistory = syncMode == HealthSyncWorker.SYNC_MODE_ALL || isFullHistorySync ||
            syncMode == HealthSyncWorker.SYNC_MODE_CORRECTION
        val shouldSyncSteps = shouldSyncHistory || syncMode == HealthSyncWorker.SYNC_MODE_STEPS
        val shouldSyncSleep = shouldSyncHistory || syncMode == HealthSyncWorker.SYNC_MODE_SLEEP

        val now = Instant.now()
        val todayDate = LocalDate.now()
        val zoneId = ZoneId.systemDefault()

        try {
            if (!healthConnectConnected) return Result.success()

            // An empty set from a successful query means permissions were revoked. A null/error
            // must remain retryable instead of being treated as a completed no-data sync.
            val granted = hcm.getGrantedPermissionsOrNull()
                ?: throw IllegalStateException("Health Connect permissions could not be queried")
            if (granted.isEmpty()) {
                SyncLogManager.addLog(
                    context,
                    hdm.getConnectedAppName(),
                    "Permissions revoked; reconnect Health Connect",
                    false
                )
                hdm.setConnected(false)
                context.sendBroadcast(Intent(WellnessWidget.ACTION_DATA_UPDATED).setPackage(context.packageName))
                WellnessWidget.refresh(context)
                return Result.success()
            }

            if (isBackgroundSync && PERMISSION_READ_IN_BACKGROUND !in granted) {
                SyncLogManager.addLog(
                    context,
                    hdm.getConnectedAppName(),
                    "Background sync skipped; allow background health access",
                    false
                )
                return Result.success()
            }

            val hasStepsPerm = granted.contains(HealthPermission.getReadPermission(StepsRecord::class))
            val hasDistPerm = granted.contains(HealthPermission.getReadPermission(DistanceRecord::class))
            val hasWeightPerm = granted.contains(HealthPermission.getReadPermission(WeightRecord::class))
            val hasActiveCalPerm = granted.contains(HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class))
            val hasTotalCalPerm = granted.contains(HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class))
            val hasSleepPerm = granted.contains(HealthPermission.getReadPermission(SleepSessionRecord::class))
            val hasExercisePerm = granted.contains(HealthPermission.getReadPermission(ExerciseSessionRecord::class))
            val hasHistoryPerm = granted.contains(PERMISSION_READ_HISTORY)

            val maxHistoryDays = if (hasHistoryPerm) {
                HealthDataManager.SYNC_HISTORY_DAYS
            } else {
                minOf(HealthDataManager.SYNC_HISTORY_DAYS, LIMITED_HISTORY_DAYS)
            }

            val prefs = context.getSharedPreferences("health_data_pref", Context.MODE_PRIVATE)
            val editor = prefs.edit()
            var stepHistoryHadReadFailures = false
            var metricReadHadFailures = false

            val historyRange = if (isFullHistorySync) {
                val start = historyStartOffset.coerceIn(0, maxHistoryDays - 1)
                start..minOf(start + HealthSyncWorker.HISTORY_CHUNK_SIZE - 1, maxHistoryDays - 1)
            } else if (syncMode == HealthSyncWorker.SYNC_MODE_CORRECTION) {
                0..minOf(6, maxHistoryDays - 1)
            } else {
                0..minOf(1, maxHistoryDays - 1)
            }

            val startDate = todayDate.minusDays(historyRange.last.toLong()).toString()
            val existingMetrics = roomWriter.repository.getMetricsMap(startDate, todayDate.toString())

            if (hasWeightPerm && (shouldSyncSteps || shouldSyncSleep)) {
                val weightRecords = hcm.readWeightRecordsOrNull(
                    todayDate.minusDays(historyRange.last.toLong()).atStartOfDay(zoneId).toInstant(),
                    todayDate.plusDays(1).atStartOfDay(zoneId).toInstant()
                )
                if (weightRecords == null) {
                    metricReadHadFailures = true
                } else {
                    weightRecords
                        .groupBy { it.time.atZone(zoneId).toLocalDate().toString() }
                        .forEach { (dateKey, records) ->
                            val latest = records.maxByOrNull { it.time } ?: return@forEach
                            val weightKg = latest.weight.inKilograms
                            hdm.saveWeight(dateKey, weightKg)
                            roomWriter.upsertMetric(
                                date = dateKey,
                                weightKg = weightKg,
                                source = "health_connect:$healthSourceIdentity"
                            )
                        }
                }
            }

            for (i in historyRange) {
                val date = todayDate.minusDays(i.toLong())
                val dateKey = date.toString()

                val existing = existingMetrics[dateKey]
                val isToday = i == 0
                val needsSteps = isToday || i == 1 || healthConnectSourceChanged || existing?.stepsSynced != true ||
                    existing?.stepsSyncStatus != "SYNCED" || existing?.stepsSource != "health_connect:$healthSourceIdentity"
                val needsSleep = isToday || i == 1 || existing?.sleepHours == null
                val needsWalkingDuration = isToday || i == 1 || isFullHistorySync ||
                    syncMode == HealthSyncWorker.SYNC_MODE_CORRECTION

                if (!isToday && !needsSteps && !needsSleep && !(hasExercisePerm && needsWalkingDuration)) {
                    continue
                }

                val dayStart = date.atStartOfDay(zoneId).toInstant()
                val dayEnd = if (isToday) now else date.plusDays(1).atStartOfDay(zoneId).toInstant()

                // Single read pass for today and historical days (no duplicate today queries).
                if (shouldSyncSteps && hasStepsPerm && needsSteps) {
                    val steps = hcm.readStepsWithFallback(dayStart, dayEnd)
                    if (steps != null) {
                        if (isToday) {
                            editor.putString("steps_count", "%,d".format(Locale.US, steps))
                        }
                        hdm.saveHistoricalSteps(dateKey, steps)
                        hdm.markWellnessMetricSynced(dateKey, isSteps = true)
                        roomWriter.upsertMetric(
                            date = dateKey,
                            steps = steps,
                            stepsSynced = true,
                            source = "health_connect:$healthSourceIdentity"
                        )
                    } else {
                        stepHistoryHadReadFailures = true
                    }

                    if (hasDistPerm) {
                        val distMeters = hcm.readDistanceMetersOrNull(dayStart, dayEnd)
                        if (distMeters != null) {
                            val dist = distMeters / 1000.0
                            if (isToday) {
                                editor.putString("distance_val", "%.2f km".format(Locale.US, dist))
                            }
                            hdm.saveHistoricalDistance(dateKey, dist)
                            roomWriter.upsertMetric(
                                date = dateKey,
                                distanceKm = dist,
                                source = "health_connect:$healthSourceIdentity"
                            )
                        } else {
                            metricReadHadFailures = true
                        }
                    }

                    var activeSynced = false
                    if (hasActiveCalPerm) {
                        val activeBurned = hcm.readActiveCaloriesOrNull(dayStart, dayEnd)
                        if (activeBurned != null) {
                            hdm.saveHistoricalActiveCalories(dateKey, activeBurned)
                            roomWriter.upsertMetric(
                                date = dateKey,
                                activeCalories = activeBurned,
                                source = "health_connect:$healthSourceIdentity"
                            )
                            activeSynced = activeBurned > 0
                        } else {
                            metricReadHadFailures = true
                        }
                    }

                    if (!activeSynced && hasTotalCalPerm) {
                        val burnedCals = hcm.readTotalCaloriesOrNull(dayStart, dayEnd)
                        if (burnedCals != null && burnedCals > 0) {
                            if (isToday) {
                                editor.putString("calories_burnt", "%.0f".format(Locale.US, burnedCals))
                            } else {
                                hdm.saveHistoricalCalories(dateKey, burnedCals)
                            }
                            roomWriter.upsertMetric(
                                date = dateKey,
                                totalCalories = burnedCals,
                                source = "health_connect:$healthSourceIdentity"
                            )
                        } else if (burnedCals == null) {
                            metricReadHadFailures = true
                        }
                    }
                }

                if (shouldSyncSleep && hasSleepPerm && needsSleep) {
                    val sessions = hcm.readSleepSessionsOrNull(dayStart, dayEnd)
                    if (sessions != null) {
                        val mins = sleepMinutesWithin(sessions, dayStart, dayEnd)
                        if (isToday) {
                            editor.putString("sleep_hours", "${mins / 60}h ${mins % 60}m")
                        }
                        hdm.saveHistoricalSleep(dateKey, mins / 60.0)
                        hdm.markWellnessMetricSynced(dateKey, isSteps = false)
                        roomWriter.upsertMetric(
                            date = dateKey,
                            sleepHours = mins / 60.0,
                            source = "health_connect:$healthSourceIdentity"
                        )
                    } else {
                        metricReadHadFailures = true
                    }
                }

                if (shouldSyncSteps && hasExercisePerm && needsWalkingDuration) {
                    val walkingMinutes = hcm.readWalkingDurationMinutesOrNull(dayStart, dayEnd)
                    if (walkingMinutes != null) {
                        hdm.saveHistoricalWalkingDuration(dateKey, walkingMinutes)
                    } else {
                        metricReadHadFailures = true
                    }
                }
            }

            if (isFullHistorySync && hasHistoryPerm) {
                val historyComplete = hasStepsPerm && !stepHistoryHadReadFailures && hdm.isStepHistoryComplete()
                hdm.setInitialHistorySyncDone(historyComplete)
                if (historyComplete) hdm.markHealthConnectSourceSynced(healthSourceIdentity)
            }

            editor.apply()
            hdm.pruneHistoricalData()
            roomWriter.pruneToRetentionWindow()

            val readFailed = stepHistoryHadReadFailures || metricReadHadFailures
            if (!readFailed) {
                val timestamp = SimpleDateFormat("hh:mm a, dd MMM", Locale.US).format(Date())
                hdm.setLastSyncTime(timestamp)
            }

            val isFinalHistoryChunk = historyStartOffset + HealthSyncWorker.HISTORY_CHUNK_SIZE >= maxHistoryDays
            if (syncMode != HealthSyncWorker.SYNC_MODE_HISTORY || isFinalHistoryChunk) {
                val metrics = mutableListOf<String>()
                if (shouldSyncSteps && hasStepsPerm) metrics.add("Steps")
                if (shouldSyncSleep && hasSleepPerm) metrics.add("Sleep")

                val syncLabel = if (syncMode == HealthSyncWorker.SYNC_MODE_HISTORY) "History sync" else "Auto-Synced"
                val msg = if (metrics.isEmpty()) "Background Check (No updates)"
                    else "${if (readFailed) "Partial sync; retrying" else syncLabel}: ${metrics.joinToString(", ")}"
                SyncLogManager.addLog(context, hdm.getConnectedAppName(), msg, !readFailed)
            }

            context.sendBroadcast(Intent(WellnessWidget.ACTION_DATA_UPDATED).setPackage(context.packageName))
            WellnessWidget.refresh(context)

            return if (readFailed) Result.retry() else Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLogger.e("HealthSyncManager", "Sync Failed", e)
            return Result.retry()
        }
    }

    private fun sleepMinutesWithin(
        sessions: List<SleepSessionRecord>,
        windowStart: Instant,
        windowEnd: Instant
    ): Long {
        val intervals = sessions.mapNotNull { session ->
            val clippedStart = maxOf(session.startTime, windowStart)
            val clippedEnd = minOf(session.endTime, windowEnd)
            if (clippedEnd.isAfter(clippedStart)) clippedStart to clippedEnd else null
        }.sortedBy { it.first }

        var mergedStart: Instant? = null
        var mergedEnd: Instant? = null
        var totalMillis = 0L
        for ((start, end) in intervals) {
            val currentEnd = mergedEnd
            if (currentEnd == null || start.isAfter(currentEnd)) {
                if (mergedStart != null && currentEnd != null) {
                    totalMillis += java.time.Duration.between(mergedStart, currentEnd).toMillis()
                }
                mergedStart = start
                mergedEnd = end
            } else if (end.isAfter(currentEnd)) {
                mergedEnd = end
            }
        }
        if (mergedStart != null && mergedEnd != null) {
            totalMillis += java.time.Duration.between(mergedStart, mergedEnd).toMillis()
        }
        return java.util.concurrent.TimeUnit.MILLISECONDS.toMinutes(totalMillis)
    }

    companion object {
        internal const val PERMISSION_READ_HISTORY = "android.permission.health.READ_HEALTH_DATA_HISTORY"
        internal const val PERMISSION_READ_IN_BACKGROUND = "android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND"
        internal const val LIMITED_HISTORY_DAYS = 30
    }
}

/** Serializes manual and scheduled provider reads/writes within the app process. */
private object HealthSyncCoordinator {
    private val mutex = Mutex()
    suspend fun <T> withLock(block: suspend () -> T): T = mutex.withLock { block() }
}
