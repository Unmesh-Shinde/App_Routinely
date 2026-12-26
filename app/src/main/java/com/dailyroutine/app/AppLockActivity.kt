package com.dailyroutine.app

import android.os.Bundle
import android.text.InputFilter
import android.text.InputType
import android.view.View
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.launch

class AppLockActivity : AppCompatActivity() {
	private var unlocked = false
	private var verifyingPin = false

	override fun onCreate(savedInstanceState: Bundle?) {
		enableEdgeToEdge()
		super.onCreate(savedInstanceState)
		setContentView(R.layout.activity_app_lock)
		InsetHelper.applySystemBarsAndImePadding(findViewById(R.id.appLockRoot))

		val tvHint = findViewById<TextView>(R.id.tvLockHint)
		val tvPinHint = findViewById<TextView>(R.id.tvPinHint)
		val pinGroup = findViewById<View>(R.id.pinUnlockGroup)
		val etPin = findViewById<EditText>(R.id.etUnlockPin)
		val btnUnlock = findViewById<MaterialButton>(R.id.btnUnlockWithPin)
		val btnBiometric = findViewById<MaterialButton>(R.id.btnUnlockWithBiometric)
		val btnFallbackToPin = findViewById<MaterialButton>(R.id.btnFallbackToPin)

		onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
			override fun handleOnBackPressed() {
				finishAffinity()
			}
		})

		etPin.filters = arrayOf(InputFilter.LengthFilter(6))
		etPin.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD

		fun showPinMode() {
			pinGroup.visibility = View.VISIBLE
			btnBiometric.visibility = View.GONE
			btnFallbackToPin.visibility = View.GONE
			tvHint.text = "Enter your PIN to unlock"
			etPin.hint = "Enter PIN"
			val savedHint = UserSettingsStore.getManualPinHint(this)
			if (savedHint.isNotBlank()) {
				tvPinHint.text = "Hint: $savedHint"
				tvPinHint.visibility = View.VISIBLE
			} else {
				tvPinHint.visibility = View.GONE
			}
		}

		btnUnlock.setOnClickListener {
			if (verifyingPin) return@setOnClickListener
			val lockoutRemainingMs = UserSettingsStore.getPinLockoutRemainingMs(this)
			if (lockoutRemainingMs > 0L) {
				val seconds = ((lockoutRemainingMs + 999L) / 1000L)
				etPin.error = "Too many attempts. Try again in ${seconds}s"
				return@setOnClickListener
			}

			val pin = etPin.text.toString()
			verifyingPin = true
			btnUnlock.isEnabled = false
			lifecycleScope.launch {
				val isValid = UserSettingsStore.verifyManualPinAsync(this@AppLockActivity, pin)
				if (isFinishing || isDestroyed) return@launch
				verifyingPin = false
				btnUnlock.isEnabled = true
				val lockoutMs = UserSettingsStore.recordPinAttemptResult(this@AppLockActivity, isValid)
				if (isValid) {
					completeUnlock()
				} else if (lockoutMs > 0L) {
					val seconds = ((lockoutMs + 999L) / 1000L)
					etPin.error = "Too many attempts. Try again in ${seconds}s"
				} else {
					etPin.error = "Incorrect 6-digit PIN"
					Toast.makeText(this@AppLockActivity, "Incorrect PIN", Toast.LENGTH_SHORT).show()
				}
			}
		}

		if (UserSettingsStore.getLockMethod(this) == UserSettingsStore.LOCK_METHOD_BIOMETRIC) {
			pinGroup.visibility = View.GONE
			tvPinHint.visibility = View.GONE
			btnBiometric.visibility = View.VISIBLE
			val hasPinFallback = UserSettingsStore.hasManualPin(this)
			btnFallbackToPin.visibility = if (hasPinFallback) View.VISIBLE else View.GONE
			btnFallbackToPin.setOnClickListener { showPinMode() }
			tvHint.text = "Use fingerprint or face unlock to continue."
			btnBiometric.setOnClickListener { showBiometricPrompt() }
			if (!AppLockCoordinator.isBiometricAvailable(this) && hasPinFallback) {
				showPinMode()
			} else {
				showBiometricPrompt()
			}
		} else {
			showPinMode()
		}
	}

	private fun showBiometricPrompt() {
		if (!AppLockCoordinator.isBiometricAvailable(this)) {
			Toast.makeText(this, "Biometric unlock is not available on this device right now.", Toast.LENGTH_LONG).show()
			return
		}

		val prompt = BiometricPrompt(
			this,
			ContextCompat.getMainExecutor(this),
			object : BiometricPrompt.AuthenticationCallback() {
				override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
					super.onAuthenticationSucceeded(result)
					completeUnlock()
				}

				override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
					super.onAuthenticationError(errorCode, errString)
					if (!unlocked) {
						Toast.makeText(this@AppLockActivity, errString, Toast.LENGTH_SHORT).show()
					}
				}
			}
		)

		val promptInfo = BiometricPrompt.PromptInfo.Builder()
			.setTitle("Unlock Routinely")
			.setSubtitle("Use fingerprint or face unlock to continue")
			.setNegativeButtonText("Cancel")
			.setAllowedAuthenticators(androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK)
			.build()

		prompt.authenticate(promptInfo)
	}

	private fun completeUnlock() {
		unlocked = true
		AppLockCoordinator.markUnlocked()
		finish()
	}

	override fun onDestroy() {
		if (!unlocked) AppLockCoordinator.markLockScreenClosed()
		super.onDestroy()
	}
}
