package com.dailyroutine.app

import android.widget.EditText
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class SettingsPinVisibilityTest {
    @Test
    fun pinMaskTransformationHidesDigitsWhilePreservingInputValue() {
        val transformationClass = Class.forName("com.dailyroutine.app.SettingsActivity\$PinMaskTransformationMethod")
        val transformation = transformationClass.getDeclaredConstructor().apply { isAccessible = true }.newInstance()!!
        val editText = EditText(ApplicationProvider.getApplicationContext())
        editText.setText("123456")

        val method = transformationClass.getMethod("getTransformation", CharSequence::class.java, android.view.View::class.java)
        val displayedText = method.invoke(transformation, editText.text, editText)?.toString()
            ?: error("PIN transformation returned no display text")

        assertEquals("123456", editText.text.toString())
        assertEquals("••••••", displayedText)
    }
}
