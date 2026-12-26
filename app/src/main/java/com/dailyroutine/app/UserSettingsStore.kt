package com.dailyroutine.app

import android.content.Context
import android.util.Base64
import androidx.appcompat.app.AppCompatDelegate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object UserSettingsStore {
	const val THEME_SYSTEM = "system"
	const val THEME_LIGHT = "light"
	const val THEME_DARK = "dark"

	const val LOCK_METHOD_PIN = "pin"
	const val LOCK_METHOD_BIOMETRIC = "biometric"

	const val LOCK_TIMEOUT_IMMEDIATE = 0L
	const val LOCK_TIMEOUT_10_MIN = 10L * 60L * 1000L
	const val LOCK_TIMEOUT_30_MIN = 30L * 60L * 1000L
	const val LOCK_TIMEOUT_60_MIN = 60L * 60L * 1000L

	private const val PREFS = "user_settings"
	private const val KEY_THEME_MODE = "theme_mode"
	private const val KEY_APP_LOCK_ENABLED = "app_lock_enabled"
	private const val KEY_LOCK_METHOD = "lock_method"
	private const val KEY_LOCK_TIMEOUT_MS = "lock_timeout_ms"
	private const val KEY_PIN_SALT = "pin_salt"
	private const val KEY_PIN_HASH = "pin_hash"
	private const val KEY_PIN_HINT = "pin_hint"
	private const val KEY_PIN_ALGORITHM = "pin_algorithm"
	private const val KEY_PREVIOUS_PIN_SALT = "previous_pin_salt"
	private const val KEY_PREVIOUS_PIN_HASH = "previous_pin_hash"
	private const val KEY_PREVIOUS_PIN_ALGORITHM = "previous_pin_algorithm"
	private const val KEY_NUTRITION_POLICY_ACKNOWLEDGED = "nutrition_policy_acknowledged"
	private const val KEY_NUTRITION_POLICY_ACKNOWLEDGED_DATE = "nutrition_policy_acknowledged_date"
	private const val KEY_PIN_FAILED_ATTEMPTS = "pin_failed_attempts"
	private const val KEY_PIN_LOCKOUT_UNTIL_MS = "pin_lockout_until_ms"
	private const val PIN_MAX_FREE_ATTEMPTS = 5
	private const val PIN_BASE_LOCKOUT_MS = 30_000L
	private const val PIN_MAX_LOCKOUT_MS = 5L * 60_000L
	private const val PIN_ALGORITHM_PBKDF2 = "pbkdf2_sha256_v1"
	private const val PBKDF2_ITERATIONS = 180_000
	private const val PBKDF2_KEY_LENGTH_BITS = 256

	private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

	fun getThemeMode(context: Context): String = prefs(context).getString(KEY_THEME_MODE, THEME_SYSTEM) ?: THEME_SYSTEM

	fun setThemeMode(context: Context, mode: String) {
		prefs(context).edit().putString(KEY_THEME_MODE, mode).apply()
		applyTheme(mode)
	}

	fun applySavedTheme(context: Context) = applyTheme(getThemeMode(context))

	fun applyTheme(mode: String) {
		AppCompatDelegate.setDefaultNightMode(
			when (mode) {
				THEME_LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
				THEME_DARK -> AppCompatDelegate.MODE_NIGHT_YES
				else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
			}
		)
	}

	fun isAppLockEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_APP_LOCK_ENABLED, false)
	fun setAppLockEnabled(context: Context, enabled: Boolean) = prefs(context).edit().putBoolean(KEY_APP_LOCK_ENABLED, enabled).apply()

	fun getLockMethod(context: Context): String = prefs(context).getString(KEY_LOCK_METHOD, LOCK_METHOD_PIN) ?: LOCK_METHOD_PIN
	fun setLockMethod(context: Context, method: String) = prefs(context).edit().putString(KEY_LOCK_METHOD, method).apply()

	fun getLockTimeoutMs(context: Context): Long = prefs(context).getLong(KEY_LOCK_TIMEOUT_MS, LOCK_TIMEOUT_IMMEDIATE)
	fun setLockTimeoutMs(context: Context, timeoutMs: Long) = prefs(context).edit().putLong(KEY_LOCK_TIMEOUT_MS, timeoutMs).apply()

	fun shouldLockAfterBackground(context: Context, backgroundDurationMs: Long): Boolean {
		val timeoutMs = getLockTimeoutMs(context)
		return timeoutMs == LOCK_TIMEOUT_IMMEDIATE || backgroundDurationMs >= timeoutMs
	}

	fun hasManualPin(context: Context): Boolean = !prefs(context).getString(KEY_PIN_HASH, null).isNullOrBlank()

	fun setManualPin(context: Context, pin: String, hint: String = ""): Boolean {
		if (!pin.matches(Regex("\\d{6}"))) return false
		val settings = prefs(context)
		if (matchesSavedPin(pin, settings.getString(KEY_PIN_SALT, null), settings.getString(KEY_PIN_HASH, null), settings.getString(KEY_PIN_ALGORITHM, null)) ||
			isManualPinPreviouslyUsed(context, pin)
		) return false

		val currentSalt = settings.getString(KEY_PIN_SALT, null)
		val currentHash = settings.getString(KEY_PIN_HASH, null)
		val currentAlgorithm = settings.getString(KEY_PIN_ALGORITHM, null)
		val editor = settings.edit()
		if (!currentSalt.isNullOrBlank() && !currentHash.isNullOrBlank()) {
			editor.putString(KEY_PREVIOUS_PIN_SALT, currentSalt)
				.putString(KEY_PREVIOUS_PIN_HASH, currentHash)
				.putString(KEY_PREVIOUS_PIN_ALGORITHM, currentAlgorithm)
		}
		return storeManualPin(context, pin, hint, editor)
	}

	fun isManualPinPreviouslyUsed(context: Context, pin: String): Boolean {
		if (!pin.matches(Regex("\\d{6}"))) return false
		val settings = prefs(context)
		return matchesSavedPin(
			pin,
			settings.getString(KEY_PREVIOUS_PIN_SALT, null),
			settings.getString(KEY_PREVIOUS_PIN_HASH, null),
			settings.getString(KEY_PREVIOUS_PIN_ALGORITHM, null)
		)
	}

	private fun storeManualPin(context: Context, pin: String, hint: String, editor: android.content.SharedPreferences.Editor = prefs(context).edit()): Boolean {
		val salt = ByteArray(32).also { SecureRandom().nextBytes(it) }
		val saltText = Base64.encodeToString(salt, Base64.NO_WRAP)
		val hash = hashPinPbkdf2(pin, saltText)
		editor
			.putString(KEY_PIN_SALT, saltText)
			.putString(KEY_PIN_HASH, hash)
			.putString(KEY_PIN_HINT, hint.trim())
			.putString(KEY_PIN_ALGORITHM, PIN_ALGORITHM_PBKDF2)
			.apply()
		return true
	}

	fun getManualPinHint(context: Context): String = prefs(context).getString(KEY_PIN_HINT, "")?.trim().orEmpty()

	suspend fun verifyManualPinAsync(context: Context, pin: String): Boolean =
		withContext(Dispatchers.Default) { verifyManualPin(context, pin) }

	/** Single-pass async PIN update returning a validation error key or null on success. */
	suspend fun trySetManualPinAsync(context: Context, newPin: String, hint: String = ""): String? =
		withContext(Dispatchers.Default) {
			if (!newPin.matches(Regex("\\d{6}"))) return@withContext "format"
			val settings = prefs(context)
			val currentSalt = settings.getString(KEY_PIN_SALT, null)
			val currentHash = settings.getString(KEY_PIN_HASH, null)
			val currentAlgorithm = settings.getString(KEY_PIN_ALGORITHM, null)
			if (matchesSavedPin(newPin, currentSalt, currentHash, currentAlgorithm)) return@withContext "same"
			if (matchesSavedPin(
					newPin,
					settings.getString(KEY_PREVIOUS_PIN_SALT, null),
					settings.getString(KEY_PREVIOUS_PIN_HASH, null),
					settings.getString(KEY_PREVIOUS_PIN_ALGORITHM, null)
				)
			) return@withContext "reused"
			val editor = settings.edit()
			if (!currentSalt.isNullOrBlank() && !currentHash.isNullOrBlank()) {
				editor.putString(KEY_PREVIOUS_PIN_SALT, currentSalt)
					.putString(KEY_PREVIOUS_PIN_HASH, currentHash)
					.putString(KEY_PREVIOUS_PIN_ALGORITHM, currentAlgorithm)
			}
			storeManualPin(context, newPin, hint, editor)
			null
		}

	fun getPinLockoutRemainingMs(context: Context, nowMs: Long = System.currentTimeMillis()): Long {
		val untilMs = prefs(context).getLong(KEY_PIN_LOCKOUT_UNTIL_MS, 0L)
		return (untilMs - nowMs).coerceAtLeast(0L)
	}

	fun recordPinAttemptResult(context: Context, succeeded: Boolean, nowMs: Long = System.currentTimeMillis()): Long {
		val settings = prefs(context)
		if (succeeded) {
			settings.edit()
				.putInt(KEY_PIN_FAILED_ATTEMPTS, 0)
				.putLong(KEY_PIN_LOCKOUT_UNTIL_MS, 0L)
				.apply()
			return 0L
		}
		val failures = settings.getInt(KEY_PIN_FAILED_ATTEMPTS, 0) + 1
		val lockoutMs = if (failures >= PIN_MAX_FREE_ATTEMPTS) {
			val exponent = (failures - PIN_MAX_FREE_ATTEMPTS).coerceAtMost(4)
			(PIN_BASE_LOCKOUT_MS shl exponent).coerceAtMost(PIN_MAX_LOCKOUT_MS)
		} else 0L
		settings.edit()
			.putInt(KEY_PIN_FAILED_ATTEMPTS, failures)
			.putLong(KEY_PIN_LOCKOUT_UNTIL_MS, if (lockoutMs > 0L) nowMs + lockoutMs else 0L)
			.apply()
		return lockoutMs
	}

	fun verifyManualPin(context: Context, pin: String): Boolean {
		if (!pin.matches(Regex("\\d{6}"))) return false
		val settings = prefs(context)
		val savedSalt = settings.getString(KEY_PIN_SALT, null) ?: return false
		val savedHash = settings.getString(KEY_PIN_HASH, null) ?: return false
		val algorithm = settings.getString(KEY_PIN_ALGORITHM, null)

		return if (algorithm == PIN_ALGORITHM_PBKDF2) {
			constantTimeBase64Equals(hashPinPbkdf2(pin, savedSalt), savedHash)
		} else {
			val verifiedLegacyPin = constantTimeBase64Equals(hashPinLegacySha256(pin, savedSalt), savedHash)
			if (verifiedLegacyPin) {
				// Migrate existing SHA-256 PINs after a successful unlock so users are not locked out.
				storeManualPin(context, pin, getManualPinHint(context))
			}
			verifiedLegacyPin
		}
	}

	private fun matchesSavedPin(pin: String, salt: String?, hash: String?, algorithm: String?): Boolean {
		if (salt.isNullOrBlank() || hash.isNullOrBlank()) return false
		return if (algorithm == PIN_ALGORITHM_PBKDF2) {
			constantTimeBase64Equals(hashPinPbkdf2(pin, salt), hash)
		} else {
			constantTimeBase64Equals(hashPinLegacySha256(pin, salt), hash)
		}
	}

	private fun hashPinPbkdf2(pin: String, salt: String): String {
		val saltBytes = Base64.decode(salt, Base64.NO_WRAP)
		val spec = PBEKeySpec(pin.toCharArray(), saltBytes, PBKDF2_ITERATIONS, PBKDF2_KEY_LENGTH_BITS)
		return try {
			val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
			Base64.encodeToString(bytes, Base64.NO_WRAP)
		} finally {
			spec.clearPassword()
		}
	}

	private fun hashPinLegacySha256(pin: String, salt: String): String {
		val digest = MessageDigest.getInstance("SHA-256")
		val bytes = digest.digest("$salt:$pin".toByteArray(Charsets.UTF_8))
		return Base64.encodeToString(bytes, Base64.NO_WRAP)
	}

	private fun constantTimeBase64Equals(left: String, right: String): Boolean {
		return try {
			MessageDigest.isEqual(
				Base64.decode(left, Base64.NO_WRAP),
				Base64.decode(right, Base64.NO_WRAP)
			)
		} catch (_: IllegalArgumentException) {
			false
		}
	}

	fun hasAcknowledgedNutritionPolicy(context: Context): Boolean {
		return prefs(context).getBoolean(KEY_NUTRITION_POLICY_ACKNOWLEDGED, false)
	}

	fun getNutritionPolicyAcknowledgedDate(context: Context): String? {
		return prefs(context).getString(KEY_NUTRITION_POLICY_ACKNOWLEDGED_DATE, null)
	}

	fun setNutritionPolicyAcknowledged(context: Context, date: String) {
		prefs(context).edit()
			.putBoolean(KEY_NUTRITION_POLICY_ACKNOWLEDGED, true)
			.putString(KEY_NUTRITION_POLICY_ACKNOWLEDGED_DATE, date)
			.apply()
	}
}
