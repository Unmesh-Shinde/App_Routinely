package com.dailyroutine.app

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import android.text.Html
import android.text.InputFilter
import android.text.InputType
import android.text.method.ReplacementTransformationMethod
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.switchmaterial.SwitchMaterial
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class SettingsActivity : AppCompatActivity() {
	private lateinit var switchAppLock: SwitchMaterial
	private lateinit var tvLockSummary: TextView
	private lateinit var radioMethodPin: RadioButton
	private lateinit var radioMethodBiometric: RadioButton
	private lateinit var btnChangePin: MaterialButton
	private lateinit var btnClearLoggedLists: MaterialButton
	private lateinit var btnClearDataAndCache: MaterialButton
	private lateinit var btnBackupToDrive: MaterialButton
	private lateinit var btnRestoreFromDrive: MaterialButton
	private lateinit var tvDriveBackupStatus: TextView
	private var pendingDriveAction: DriveAction? = null
	private val driveAuthorizationLauncher = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
		val data = result.data
		if (result.resultCode != RESULT_OK || data == null) {
			pendingDriveAction = null
			setDriveButtonsEnabled(true)
			showDriveResult(
				GoogleDriveBackupMessages.authorizationIncompleteTitle,
				GoogleDriveBackupMessages.authorizationIncompleteMessage
			)
			return@registerForActivityResult
		}
		try {
			val token = Identity.getAuthorizationClient(this)
				.getAuthorizationResultFromIntent(data).accessToken
			if (token.isNullOrBlank()) throw IllegalStateException(GoogleDriveBackupMessages.authorizationUnavailableMessage)
			continueDriveAction(token)
		} catch (error: Exception) {
			pendingDriveAction = null
			setDriveButtonsEnabled(true)
			showDriveResult(GoogleDriveBackupMessages.authorizationIncompleteTitle, GoogleDriveBackupMessages.authorizationUnavailableMessage)
		}
	}

	private enum class DriveAction { BACKUP, RESTORE }

	private class PinMaskTransformationMethod : ReplacementTransformationMethod() {
		override fun getOriginal(): CharArray = charArrayOf('0', '1', '2', '3', '4', '5', '6', '7', '8', '9')
		override fun getReplacement(): CharArray = CharArray(10) { '\u2022' }
	}

	override fun onCreate(savedInstanceState: Bundle?) {
		enableEdgeToEdge()
		super.onCreate(savedInstanceState)
		setContentView(R.layout.activity_settings)
		InsetHelper.applyTopPadding(findViewById(R.id.appBar))
		InsetHelper.applyBottomPadding(findViewById(R.id.settingsScroll))

		val toolbar = findViewById<Toolbar>(R.id.toolbar)
		setSupportActionBar(toolbar)
		supportActionBar?.setDisplayHomeAsUpEnabled(true)
		toolbar.navigationIcon?.setTint(ContextCompat.getColor(this, R.color.textPrimary))
		toolbar.setNavigationOnClickListener { finish() }

		switchAppLock = findViewById(R.id.switchAppLock)
		tvLockSummary = findViewById(R.id.tvLockSummary)
		radioMethodPin = findViewById(R.id.radioUnlockPin)
		radioMethodBiometric = findViewById(R.id.radioUnlockBiometric)
		btnChangePin = findViewById(R.id.btnChangePin)
		btnClearLoggedLists = findViewById(R.id.btnClearLoggedLists)
		btnClearDataAndCache = findViewById(R.id.btnClearDataAndCache)
		btnBackupToDrive = findViewById(R.id.btnBackupToDrive)
		btnRestoreFromDrive = findViewById(R.id.btnRestoreFromDrive)
		tvDriveBackupStatus = findViewById(R.id.tvDriveBackupStatus)

		setupThemeSettings()
		setupLockSettings()
		setupClearData()
		setupDriveBackup()
		setupGuideAndPolicy()
		updateLockSummary()
	}

	override fun onResume() {
		super.onResume()
		updatePolicyAckChip()
	}

	private fun setupGuideAndPolicy() {
		findViewById<View>(R.id.btnSettingsViewAppGuide).setOnClickListener {
			startActivity(Intent(this, FeatureTourActivity::class.java))
		}
		findViewById<View>(R.id.btnSettingsViewNutritionPolicy).setOnClickListener {
			startActivity(Intent(this, NutritionPolicyActivity::class.java))
		}
		findViewById<View>(R.id.btnSettingsDownloadNutritionPdf).setOnClickListener {
			val file = NutritionPdfExporter.generatePdf(this)
			if (file != null && file.exists()) {
				Toast.makeText(this, "Downloaded to Downloads folder: ${file.name}", Toast.LENGTH_LONG).show()
			} else {
				Toast.makeText(this, "Failed to download PDF. Please try again.", Toast.LENGTH_SHORT).show()
			}
		}
		updatePolicyAckChip()
	}

	private fun updatePolicyAckChip() {
		val tvChip = findViewById<TextView>(R.id.tvSettingsPolicyAckChip) ?: return
		val isAck = UserSettingsStore.hasAcknowledgedNutritionPolicy(this)
		if (isAck) {
			tvChip.text = "✓ Acknowledged"
			tvChip.setTextColor(ContextCompat.getColor(this, R.color.healthNutrition))
		} else {
			tvChip.text = "⚠️ Unacknowledged"
			tvChip.setTextColor(ContextCompat.getColor(this, R.color.calorieStatusOrange))
		}
	}

	private fun setupDriveBackup() {
		tvDriveBackupStatus.text = GoogleDriveBackupMessages.idleStatus
		btnBackupToDrive.setOnClickListener {
			AlertDialog.Builder(this)
				.setTitle(GoogleDriveBackupMessages.backupConfirmationTitle)
				.setMessage(GoogleDriveBackupMessages.backupConfirmationMessage)
				.setPositiveButton("Continue") { _, _ -> requestDriveAccess(DriveAction.BACKUP) }
				.setNegativeButton("Cancel", null)
				.show()
		}
		btnRestoreFromDrive.setOnClickListener {
			AlertDialog.Builder(this)
				.setTitle(GoogleDriveBackupMessages.restoreSearchTitle)
				.setMessage(GoogleDriveBackupMessages.restoreSearchMessage)
				.setPositiveButton("Search backups") { _, _ -> requestDriveAccess(DriveAction.RESTORE) }
				.setNegativeButton("Cancel", null)
				.show()
		}
	}

	private fun requestDriveAccess(action: DriveAction) {
		pendingDriveAction = action
		setDriveButtonsEnabled(false)
		setDriveStatus(GoogleDriveBackupMessages.connectingStatus)
		val request = AuthorizationRequest.builder()
			.setRequestedScopes(listOf(Scope(GoogleDriveBackupManager.DRIVE_APPDATA_SCOPE)))
			.build()
		Identity.getAuthorizationClient(this).authorize(request)
			.addOnSuccessListener { result ->
				if (result.hasResolution()) {
					val resolutionIntent = result.pendingIntent
					if (resolutionIntent == null) {
						pendingDriveAction = null
						setDriveButtonsEnabled(true)
						showDriveResult(GoogleDriveBackupMessages.authorizationIncompleteTitle, GoogleDriveBackupMessages.authorizationUnavailableMessage)
						return@addOnSuccessListener
					}
					try {
						driveAuthorizationLauncher.launch(IntentSenderRequest.Builder(resolutionIntent).build())
					} catch (error: Exception) {
						pendingDriveAction = null
						setDriveButtonsEnabled(true)
						showDriveResult(GoogleDriveBackupMessages.authorizationIncompleteTitle, GoogleDriveBackupMessages.authorizationUnavailableMessage)
					}
				} else {
					val token = result.accessToken
					if (token.isNullOrBlank()) {
						pendingDriveAction = null
						setDriveButtonsEnabled(true)
						showDriveResult(GoogleDriveBackupMessages.authorizationIncompleteTitle, GoogleDriveBackupMessages.authorizationUnavailableMessage)
					} else continueDriveAction(token)
				}
			}
			.addOnFailureListener { error ->
				pendingDriveAction = null
				setDriveButtonsEnabled(true)
				showDriveResult(GoogleDriveBackupMessages.authorizationIncompleteTitle, GoogleDriveBackupMessages.authorizationUnavailableMessage)
			}
	}

	private fun continueDriveAction(accessToken: String) {
		when (pendingDriveAction) {
			DriveAction.BACKUP -> runDriveBackup(accessToken)
			DriveAction.RESTORE -> findDriveBackups(accessToken)
			null -> Unit
		}
	}

	private fun runDriveBackup(accessToken: String) {
		pendingDriveAction = null
		setDriveStatus(GoogleDriveBackupMessages.backupInProgressStatus)
		lifecycleScope.launch {
			try {
				val backup = GoogleDriveBackupManager(this@SettingsActivity).createBackup(accessToken)
				showDriveResult(
					GoogleDriveBackupMessages.backupSuccessTitle,
					GoogleDriveBackupMessages.backupSaved(formatBackupDate(backup.modifiedTime), formatBytes(backup.sizeBytes))
				)
			} catch (error: Exception) {
				showDriveFailure(GoogleDriveBackupMessages.backupFailureTitle, DriveBackupOperation.BACKUP, error)
			} finally {
				setDriveButtonsEnabled(true)
			}
		}
	}

	private fun findDriveBackups(accessToken: String) {
		pendingDriveAction = null
		setDriveStatus(GoogleDriveBackupMessages.searchInProgressStatus)
		lifecycleScope.launch {
			try {
				val backups = GoogleDriveBackupManager(this@SettingsActivity).findBackups(accessToken)
				if (backups.isEmpty()) {
					setDriveStatus(GoogleDriveBackupMessages.noBackupMessage)
					showDriveResult(GoogleDriveBackupMessages.noBackupTitle, GoogleDriveBackupMessages.noBackupMessage)
				} else {
					setDriveStatus(GoogleDriveBackupMessages.backupsFound(backups.size))
					val labels = backups.map { backup -> "${formatBackupDate(backup.modifiedTime)} · ${formatBytes(backup.sizeBytes)}" }.toTypedArray()
					AlertDialog.Builder(this@SettingsActivity)
						.setTitle("Choose a backup")
						.setItems(labels) { _, index -> confirmRestore(accessToken, backups[index]) }
						.setNegativeButton("Cancel", null)
						.show()
				}
			} catch (error: Exception) {
				showDriveFailure(GoogleDriveBackupMessages.searchFailureTitle, DriveBackupOperation.SEARCH, error)
			} finally {
				setDriveButtonsEnabled(true)
			}
		}
	}

	private fun confirmRestore(accessToken: String, backup: DriveMealBackup) {
		AlertDialog.Builder(this)
			.setTitle(GoogleDriveBackupMessages.restoreConfirmationTitle)
			.setMessage(GoogleDriveBackupMessages.restoreConfirmation(formatBackupDate(backup.modifiedTime)))
			.setPositiveButton("Restore") { _, _ -> runDriveRestore(accessToken, backup) }
			.setNegativeButton("Cancel", null)
			.show()
	}

	private fun runDriveRestore(accessToken: String, backup: DriveMealBackup) {
		setDriveStatus(GoogleDriveBackupMessages.restoreInProgressStatus)
		lifecycleScope.launch {
			try {
				GoogleDriveBackupManager(this@SettingsActivity).restoreBackup(accessToken, backup)
				showDriveResult(GoogleDriveBackupMessages.restoreSuccessTitle, GoogleDriveBackupMessages.restoreSuccessMessage)
			} catch (error: Exception) {
				showDriveFailure(GoogleDriveBackupMessages.restoreFailureTitle, DriveBackupOperation.RESTORE, error)
			} finally {
				setDriveButtonsEnabled(true)
			}
		}
	}

	private fun setDriveButtonsEnabled(enabled: Boolean) {
		btnBackupToDrive.isEnabled = enabled
		btnRestoreFromDrive.isEnabled = enabled
	}

	private fun setDriveStatus(message: String) {
		tvDriveBackupStatus.text = message
	}

	private fun showDriveResult(title: String, message: String) {
		setDriveStatus(message)
		if (!isFinishing && !isDestroyed) {
			AlertDialog.Builder(this)
				.setTitle(title)
				.setMessage(message)
				.setPositiveButton("OK", null)
				.show()
		}
	}

	private fun showDriveFailure(title: String, operation: DriveBackupOperation, error: Throwable) {
		showDriveResult(title, GoogleDriveBackupMessages.operationFailure(operation, error.message))
	}

	private fun formatBackupDate(value: String): String = runCatching {
		DateTimeFormatter.ofPattern("MMM d, yyyy h:mm a", Locale.getDefault())
			.withZone(ZoneId.systemDefault()).format(Instant.parse(value))
	}.getOrDefault(value)

	private fun formatBytes(bytes: Long): String = when {
		bytes < 1024 -> "$bytes B"
		bytes < 1024 * 1024 -> "${bytes / 1024} KB"
		else -> "${bytes / (1024 * 1024)} MB"
	}

	private fun setupClearData() {
		val options = arrayOf(
			"Nutrition Data (Meals & Templates)",
			"Workout Data (Exercises & Templates)",
			"Health Logs & Progress",
			"Reminders & Alarms"
		)

		btnClearLoggedLists.setOnClickListener {
			val checkedItems = booleanArrayOf(false, false, false, false)
			AlertDialog.Builder(this)
				.setTitle("Clear Logged Lists")
				.setMultiChoiceItems(options, checkedItems) { _, which, isChecked ->
					checkedItems[which] = isChecked
				}
				.setPositiveButton("Clear Selected") { _, _ ->
					if (checkedItems.none { it }) {
						Toast.makeText(this, "No data selected to clear.", Toast.LENGTH_SHORT).show()
						return@setPositiveButton
					}
					
					AlertDialog.Builder(this)
						.setTitle("Clear Logged Lists?")
						.setMessage("Selected logged entries will be permanently deleted. Your AI calorie and workout estimation cache will be preserved.")
						.setPositiveButton("Delete") { _, _ ->
							clearSelectedData(checkedItems, includeCache = false)
						}
						.setNegativeButton("Cancel", null)
						.show()
				}
				.setNegativeButton("Cancel", null)
				.show()
		}

		btnClearDataAndCache.setOnClickListener {
			val checkedItems = booleanArrayOf(false, false, false, false)
			AlertDialog.Builder(this)
				.setTitle("Clear Lists & AI Cache")
				.setMultiChoiceItems(options, checkedItems) { _, which, isChecked ->
					checkedItems[which] = isChecked
				}
				.setPositiveButton("Clear Selected") { _, _ ->
					if (checkedItems.none { it }) {
						Toast.makeText(this, "No data selected to clear.", Toast.LENGTH_SHORT).show()
						return@setPositiveButton
					}
					
					val warningMessageHtml = "<font color='#D32F2F'><b>WARNING:</b></font> This action will <font color='#D32F2F'><b>PERMANENTLY ERASE</b></font> all your logged meals, custom nutrition records, and <font color='#D32F2F'><b>AI</b></font> smart cache. This data <font color='#D32F2F'><b>CANNOT BE RECOVERED</b></font> once deleted. Are you absolutely sure you want to proceed?"
					val formattedMessage = Html.fromHtml(warningMessageHtml, Html.FROM_HTML_MODE_LEGACY)

					AlertDialog.Builder(this)
						.setTitle("Permanent Data Deletion Warning")
						.setMessage(formattedMessage)
						.setPositiveButton("Delete Everything Selected") { _, _ ->
							clearSelectedData(checkedItems, includeCache = true)
						}
						.setNegativeButton("Cancel", null)
						.show()
				}
				.setNegativeButton("Cancel", null)
				.show()
		}
	}

	private fun clearSelectedData(checkedItems: BooleanArray, includeCache: Boolean) {
		val planManager = PlanManager(this)
		val clearNutrition = checkedItems[0]
		val clearWorkouts = checkedItems[1]
		val clearHealth = checkedItems[2]
		val clearReminders = checkedItems[3]

		if (clearNutrition) {
			planManager.clearDietData()
			if (includeCache) {
				CalorieSearchEngine.clearCache(this)
			}
		}

		if (clearWorkouts) {
			planManager.clearWorkoutData()
		}

		if (clearReminders) {
			val reminderManager = ReminderManager(this)
			val reminders = reminderManager.getAllReminders()
			for (reminder in reminders) {
				reminderManager.deleteReminder(reminder)
			}
			getSharedPreferences("reminders_pref", MODE_PRIVATE).edit().clear().apply()
		}

		if (includeCache) {
			CalorieSearchEngine.clearCache(this)
			getSharedPreferences("calorie_cache_pref", MODE_PRIVATE).edit().clear().apply()
			getSharedPreferences("calorie_cache_pref_v6", MODE_PRIVATE).edit().clear().apply()
			getSharedPreferences("workout_met_cache_pref", MODE_PRIVATE).edit().clear().apply()
		}

		if (clearHealth) {
			getSharedPreferences("health_data_pref", MODE_PRIVATE).edit().clear().apply()
			getSharedPreferences("routine_progress_pref", MODE_PRIVATE).edit().clear().apply()
			getSharedPreferences("wellness_score_pref", MODE_PRIVATE).edit().clear().apply()
			getSharedPreferences(WellnessScoreManager.PREFS_NAME, MODE_PRIVATE).edit().clear().apply()
			getSharedPreferences("HealthBackfillPrefs", MODE_PRIVATE).edit().clear().apply()
			getSharedPreferences("sync_logs_pref", MODE_PRIVATE).edit().clear().apply()
			getSharedPreferences("app_prefs", MODE_PRIVATE).edit()
				.remove("room_health_metrics_backfill_done")
				.remove("room_health_metrics_backfill_schema_v")
				.apply()

			lifecycleScope.launch(Dispatchers.IO) {
				RoutinelyDatabase.getInstance(this@SettingsActivity).dailyHealthMetricDao().deleteAll()
				withContext(Dispatchers.Main) {
					if (isFinishing || isDestroyed) return@withContext
					val message = if (includeCache) "Selected data & AI cache cleared successfully." else "Selected logged lists cleared successfully."
					Toast.makeText(this@SettingsActivity, message, Toast.LENGTH_SHORT).show()
				}
			}
		} else {
			val message = if (includeCache) "Selected data & AI cache cleared successfully." else "Selected logged lists cleared successfully."
			Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
		}
	}

	private fun setupThemeSettings() {
		val themeGroup = findViewById<RadioGroup>(R.id.radioGroupTheme)
		when (UserSettingsStore.getThemeMode(this)) {
			UserSettingsStore.THEME_LIGHT -> themeGroup.check(R.id.radioThemeLight)
			UserSettingsStore.THEME_DARK -> themeGroup.check(R.id.radioThemeDark)
			else -> themeGroup.check(R.id.radioThemeSystem)
		}

		themeGroup.setOnCheckedChangeListener { _, checkedId ->
			val mode = when (checkedId) {
				R.id.radioThemeLight -> UserSettingsStore.THEME_LIGHT
				R.id.radioThemeDark -> UserSettingsStore.THEME_DARK
				else -> UserSettingsStore.THEME_SYSTEM
			}
			UserSettingsStore.setThemeMode(this, mode)
		}
	}

	private fun setupLockSettings() {
		switchAppLock.isChecked = UserSettingsStore.isAppLockEnabled(this)

		val timeoutGroup = findViewById<RadioGroup>(R.id.radioGroupLockTimeout)
		timeoutGroup.check(
			when (UserSettingsStore.getLockTimeoutMs(this)) {
				UserSettingsStore.LOCK_TIMEOUT_10_MIN -> R.id.radioLock10
				UserSettingsStore.LOCK_TIMEOUT_30_MIN -> R.id.radioLock30
				UserSettingsStore.LOCK_TIMEOUT_60_MIN -> R.id.radioLock60
				else -> R.id.radioLockExit
			}
		)
		timeoutGroup.setOnCheckedChangeListener { _, checkedId ->
			UserSettingsStore.setLockTimeoutMs(
				this,
				when (checkedId) {
					R.id.radioLock10 -> UserSettingsStore.LOCK_TIMEOUT_10_MIN
					R.id.radioLock30 -> UserSettingsStore.LOCK_TIMEOUT_30_MIN
					R.id.radioLock60 -> UserSettingsStore.LOCK_TIMEOUT_60_MIN
					else -> UserSettingsStore.LOCK_TIMEOUT_IMMEDIATE
				}
			)
			updateLockSummary()
		}

		val methodGroup = findViewById<RadioGroup>(R.id.radioGroupUnlockMethod)
		methodGroup.check(
			if (UserSettingsStore.getLockMethod(this) == UserSettingsStore.LOCK_METHOD_BIOMETRIC) {
				R.id.radioUnlockBiometric
			} else {
				R.id.radioUnlockPin
			}
		)
		methodGroup.setOnCheckedChangeListener { group, checkedId ->
			when (checkedId) {
				R.id.radioUnlockPin -> {
					if (!UserSettingsStore.hasManualPin(this)) {
						showSetPinDialog(
							onSaved = { applyUnlockMethod(group, UserSettingsStore.LOCK_METHOD_PIN) },
							onCancelled = { restoreUnlockMethodSelection(group) }
						)
					} else {
						showVerifyPinDialog("Confirm PIN to use PIN unlock") {
							applyUnlockMethod(group, UserSettingsStore.LOCK_METHOD_PIN)
						}
					}
				}
				R.id.radioUnlockBiometric -> {
					if (AppLockCoordinator.isBiometricAvailable(this)) {
						if (!UserSettingsStore.hasManualPin(this)) {
							showSetPinDialog(
								onSaved = { applyUnlockMethod(group, UserSettingsStore.LOCK_METHOD_BIOMETRIC) },
								onCancelled = { restoreUnlockMethodSelection(group) }
							)
						} else {
							showVerifyPinDialog("Confirm PIN to use biometric unlock") {
								applyUnlockMethod(group, UserSettingsStore.LOCK_METHOD_BIOMETRIC)
							}
						}
					} else {
						Toast.makeText(this, "Fingerprint or face unlock is not available/enrolled on this phone.", Toast.LENGTH_LONG).show()
						restoreUnlockMethodSelection(group)
					}
				}
			}
		}

		switchAppLock.setOnCheckedChangeListener { button, enabled ->
			if (!button.isPressed) return@setOnCheckedChangeListener

			if (enabled) {
				enableLockWithSelectedMethod()
			} else if (UserSettingsStore.hasManualPin(this)) {
				switchAppLock.isChecked = true
				showVerifyPinDialog(
					title = "Confirm PIN to turn off App Lock",
					onVerified = {
						UserSettingsStore.setAppLockEnabled(this, false)
						switchAppLock.isChecked = false
						AppLockCoordinator.markLockSettingsChanged(false)
						updateLockSummary()
					},
					onCancelled = {
						switchAppLock.isChecked = UserSettingsStore.isAppLockEnabled(this)
					}
				)
			} else {
				UserSettingsStore.setAppLockEnabled(this, false)
				AppLockCoordinator.markLockSettingsChanged(false)
				updateLockSummary()
			}
		}

		btnChangePin.setOnClickListener {
			showSetPinDialog(
				onSaved = {
					applyUnlockMethod(methodGroup, UserSettingsStore.LOCK_METHOD_PIN)
					Toast.makeText(this, "PIN saved", Toast.LENGTH_SHORT).show()
				}
			)
		}
	}

	private fun applyUnlockMethod(group: RadioGroup, method: String) {
		UserSettingsStore.setLockMethod(this, method)
		AppLockCoordinator.markLockSettingsChanged(UserSettingsStore.isAppLockEnabled(this))
		group.setOnCheckedChangeListener(null)
		group.check(if (method == UserSettingsStore.LOCK_METHOD_BIOMETRIC) R.id.radioUnlockBiometric else R.id.radioUnlockPin)
		setupLockSettings()
		updateLockSummary()
	}

	private fun showVerifyPinDialog(
		title: String,
		onCancelled: () -> Unit = { restoreUnlockMethodSelection(findViewById(R.id.radioGroupUnlockMethod)) },
		onVerified: () -> Unit
	) {
		val input = createPinInput("Enter your current PIN")
		val container = LinearLayout(this).apply {
			orientation = LinearLayout.VERTICAL
			setPadding(48, 16, 48, 0)
			addView(input.row)
		}
		val dialog = AlertDialog.Builder(this)
			.setTitle(title)
			.setView(container)
			.setPositiveButton("Continue", null)
			.setNegativeButton("Cancel") { _, _ -> onCancelled() }
			.create()
		dialog.setOnShowListener {
			val positiveButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
			positiveButton.setOnClickListener {
				positiveButton.isEnabled = false
				lifecycleScope.launch {
					val valid = withContext(Dispatchers.Default) {
						UserSettingsStore.verifyManualPin(this@SettingsActivity, input.editText.text.toString())
					}
					if (isFinishing || isDestroyed) return@launch
					positiveButton.isEnabled = true
					if (valid) {
						dialog.dismiss()
						onVerified()
					} else {
						input.editText.error = "Enter the correct current PIN"
					}
				}
			}
		}
		dialog.setOnCancelListener { onCancelled() }
		dialog.show()
	}

	private fun enableLockWithSelectedMethod() {
		when {
			radioMethodBiometric.isChecked -> {
				if (AppLockCoordinator.isBiometricAvailable(this)) {
					UserSettingsStore.setLockMethod(this, UserSettingsStore.LOCK_METHOD_BIOMETRIC)
					UserSettingsStore.setAppLockEnabled(this, true)
					AppLockCoordinator.markLockSettingsChanged(true)
					updateLockSummary()
				} else {
					switchAppLock.isChecked = false
					Toast.makeText(this, "Set up fingerprint or face unlock on your phone first.", Toast.LENGTH_LONG).show()
				}
			}
			UserSettingsStore.hasManualPin(this) -> {
				UserSettingsStore.setLockMethod(this, UserSettingsStore.LOCK_METHOD_PIN)
				UserSettingsStore.setAppLockEnabled(this, true)
				AppLockCoordinator.markLockSettingsChanged(true)
				updateLockSummary()
			}
			else -> {
				switchAppLock.isChecked = false
				showSetPinDialog(
					onSaved = {
						UserSettingsStore.setLockMethod(this, UserSettingsStore.LOCK_METHOD_PIN)
						radioMethodPin.isChecked = true
						UserSettingsStore.setAppLockEnabled(this, true)
						switchAppLock.isChecked = true
						AppLockCoordinator.markLockSettingsChanged(true)
						updateLockSummary()
					}
				)
			}
		}
	}

	private fun restoreUnlockMethodSelection(group: RadioGroup) {
		group.setOnCheckedChangeListener(null)
		group.check(
			if (UserSettingsStore.getLockMethod(this) == UserSettingsStore.LOCK_METHOD_BIOMETRIC) {
				R.id.radioUnlockBiometric
			} else {
				R.id.radioUnlockPin
			}
		)
		setupLockSettings()
	}

	private fun updateLockSummary() {
		val timeout = when (UserSettingsStore.getLockTimeoutMs(this)) {
			UserSettingsStore.LOCK_TIMEOUT_10_MIN -> "after 10 minutes away"
			UserSettingsStore.LOCK_TIMEOUT_30_MIN -> "after 30 minutes away"
			UserSettingsStore.LOCK_TIMEOUT_60_MIN -> "after 60 minutes away"
			else -> "as soon as you exit the app"
		}
		val method = if (UserSettingsStore.getLockMethod(this) == UserSettingsStore.LOCK_METHOD_BIOMETRIC) {
			"fingerprint or face unlock"
		} else {
			"six digit PIN"
		}
		tvLockSummary.text = if (UserSettingsStore.isAppLockEnabled(this)) {
			"Enabled. Routinely locks $timeout and unlocks with $method."
		} else {
			"Off. Select an unlock method and lock timing, then turn on App Lock."
		}
		btnChangePin.text = if (UserSettingsStore.hasManualPin(this)) "Change PIN" else "Create PIN"
	}

	private fun showSetPinDialog(onSaved: () -> Unit, onCancelled: () -> Unit = {}) {
		val hasExistingPin = UserSettingsStore.hasManualPin(this)
		val container = LinearLayout(this).apply {
			orientation = LinearLayout.VERTICAL
			setPadding(48, 16, 48, 0)
		}
		val oldPin = if (hasExistingPin) createPinInput("Enter your old PIN") else null
		val pin = createPinInput(if (hasExistingPin) "Enter new PIN" else "Enter New 6-digit PIN")
		val confirm = createPinInput("Confirm PIN")
		val hint = createHintEditText("Add a Hint").apply {
			setText(UserSettingsStore.getManualPinHint(this@SettingsActivity))
		}
		oldPin?.let { container.addView(it.row) }
		container.addView(pin.row)
		container.addView(confirm.row)
		container.addView(hint)

		val dialog = AlertDialog.Builder(this)
			.setTitle(if (hasExistingPin) "Change PIN" else "Create PIN")
			.setMessage("Use exactly six numbers. Avoid obvious PINs such as 000000 or 123456.")
			.setView(container)
			.setPositiveButton(if (hasExistingPin) "Change PIN" else "Create PIN", null)
			.setNegativeButton("Cancel") { _, _ -> onCancelled() }
			.create()

		dialog.setOnShowListener {
			val positiveButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
			positiveButton.setOnClickListener {
				val previous = oldPin?.editText?.text?.toString().orEmpty()
				val first = pin.editText.text.toString()
				val second = confirm.editText.text.toString()
				if (!first.matches(Regex("\\d{6}"))) {
					pin.editText.error = "Enter exactly 6 digits"
					return@setOnClickListener
				}
				if (first != second) {
					confirm.editText.error = "PINs do not match"
					return@setOnClickListener
				}
				if (first == "000000" || first == "123456") {
					pin.editText.error = "Choose a less obvious PIN"
					return@setOnClickListener
				}
				positiveButton.isEnabled = false
				lifecycleScope.launch {
					if (hasExistingPin && !UserSettingsStore.verifyManualPinAsync(this@SettingsActivity, previous)) {
						if (isFinishing || isDestroyed) return@launch
						positiveButton.isEnabled = true
						oldPin?.editText?.error = "Enter the correct current PIN"
						return@launch
					}
					val saveError = UserSettingsStore.trySetManualPinAsync(this@SettingsActivity, first, hint.text.toString())
					if (isFinishing || isDestroyed) return@launch
					positiveButton.isEnabled = true
					when (saveError) {
						null -> {
							dialog.dismiss()
							onSaved()
						}
						"same" -> pin.editText.error = "Choose a new PIN that is different from your current PIN"
						"reused" -> pin.editText.error = "You cannot reuse your last PIN. Choose a new PIN"
						else -> pin.editText.error = "Enter exactly 6 digits"
					}
				}
			}
		}
		dialog.setOnCancelListener { onCancelled() }
		dialog.show()
	}

	private data class PinInput(val row: LinearLayout, val editText: EditText)

	private fun createPinInput(hintText: String): PinInput {
		val editText = EditText(this).apply {
			hint = hintText
			inputType = InputType.TYPE_CLASS_NUMBER
			filters = arrayOf(InputFilter.LengthFilter(6))
			setSingleLine(true)
			transformationMethod = PinMaskTransformationMethod()
		}
		val touchTarget = (48 * resources.displayMetrics.density).toInt()
		var isRevealed = false
		val eyeButton = ImageButton(this).apply {
			setImageResource(R.drawable.ic_visibility)
			imageTintList = editText.textColors
			contentDescription = "Show PIN"
			background = ContextCompat.getDrawable(this@SettingsActivity, android.R.drawable.list_selector_background)
			scaleType = android.widget.ImageView.ScaleType.CENTER
			val density = resources.displayMetrics.density
			val iconPadding = (12 * density).toInt()
			setPadding(iconPadding, iconPadding, iconPadding, iconPadding)
			setOnClickListener {
				val cursor = editText.selectionStart.coerceAtLeast(0)
				isRevealed = !isRevealed
				editText.transformationMethod = if (isRevealed) null else PinMaskTransformationMethod()
				editText.setSelection(cursor.coerceAtMost(editText.length()))
				setImageResource(if (isRevealed) R.drawable.ic_visibility_off else R.drawable.ic_visibility)
				contentDescription = if (isRevealed) "Hide PIN" else "Show PIN"
			}
		}
		val row = LinearLayout(this).apply {
			orientation = LinearLayout.HORIZONTAL
			gravity = android.view.Gravity.CENTER_VERTICAL
			addView(editText, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
			addView(eyeButton, LinearLayout.LayoutParams(touchTarget, LinearLayout.LayoutParams.MATCH_PARENT))
		}
		return PinInput(row, editText)
	}

	private fun createHintEditText(hintText: String): EditText {
		return EditText(this).apply {
			hint = hintText
			inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
			filters = arrayOf(InputFilter.LengthFilter(80))
			setSingleLine(true)
		}
	}
}
