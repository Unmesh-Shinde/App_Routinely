package com.dailyroutine.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GoogleDriveBackupMessagesTest {
    @Test
    fun userMessagesAreClearAndContainNoTemporaryDiagnostics() {
        val messages = listOf(
            GoogleDriveBackupMessages.authorizationIncompleteMessage,
            GoogleDriveBackupMessages.backupConfirmationMessage,
            GoogleDriveBackupMessages.restoreSearchMessage,
            GoogleDriveBackupMessages.restoreConfirmation("Nov 26, 2026 4:03 PM"),
            GoogleDriveBackupMessages.backupSaved("Nov 26, 2026 4:03 PM", "36 KB"),
            GoogleDriveBackupMessages.restoreSuccessMessage,
            GoogleDriveBackupMessages.operationFailure(DriveBackupOperation.BACKUP, "secret diagnostics")
        )

        messages.forEach { message ->
            assertFalse(message.contains("resultCode", ignoreCase = true))
            assertFalse(message.contains("responseDataPresent", ignoreCase = true))
            assertFalse(message.contains("diagnostic", ignoreCase = true))
            assertFalse(message.contains("UNREGISTERED_ON_API_CONSOLE", ignoreCase = true))
        }
        assertTrue(GoogleDriveBackupMessages.authorizationIncompleteMessage.contains("No backup or restore was performed"))
    }

    @Test
    fun disabledDriveApiGetsActionableGeneralGuidance() {
        val message = GoogleDriveBackupMessages.operationFailure(
            DriveBackupOperation.SEARCH,
            "Google Drive API has not been used in project before or it is disabled"
        )

        assertTrue(message.contains("Enable the Google Drive API"))
        assertFalse(message.contains("UNREGISTERED_ON_API_CONSOLE", ignoreCase = true))
    }
}
