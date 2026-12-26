package com.dailyroutine.app

import android.app.Application
import android.os.Build
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.decode.SvgDecoder
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class RoutinelyApplication : Application(), ImageLoaderFactory {
	private val backgroundErrorHandler = CoroutineExceptionHandler { _, error ->
		AppLogger.e("RoutinelyApp", "Unhandled background coroutine error: ${error.message}", error)
	}
	private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + backgroundErrorHandler)

	override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
		.components {
			add(SvgDecoder.Factory())
			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
				add(ImageDecoderDecoder.Factory())
			} else {
				add(GifDecoder.Factory())
			}
		}
		.build()

	override fun onCreate() {
		super.onCreate()
		initializeFirebaseSecurity()
		UserSettingsStore.applySavedTheme(this)
		registerActivityLifecycleCallbacks(AppLockCoordinator)
		WaterIntakeSummaryWorker.scheduleNext(this)
		applicationScope.launch {
			NutritionRetryScheduler.schedule(this@RoutinelyApplication)
			HealthMetricsBackfillManager(this@RoutinelyApplication).backfillIfNeeded()
		}
	}

	private fun initializeFirebaseSecurity() {
		FirebaseApp.initializeApp(this)
		AppCheckInstaller.install(FirebaseAppCheck.getInstance())

		FirebaseAuth.getInstance().signInAnonymously()
			.addOnFailureListener { error ->
				AppLogger.e("RoutinelyFirebase", "Anonymous sign-in failed", error)
			}
	}
}
