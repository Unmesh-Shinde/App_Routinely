package com.dailyroutine.app

import android.content.Context
import kotlinx.coroutines.runBlocking

internal fun resetPlanRoomStoreForTest(context: Context) {
    context.getSharedPreferences("plans_pref", Context.MODE_PRIVATE).edit().clear().commit()
    runBlocking { RoutinelyDatabase.getInstance(context).planRecordDao().deleteAll() }
    PlanManager.resetPlanCacheForTests()
}
