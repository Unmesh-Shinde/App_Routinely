package com.dailyroutine.app

internal enum class DriveBackupOperation { BACKUP, SEARCH, RESTORE }

internal object GoogleDriveBackupMessages {
    const val idleStatus = "Google Drive backup activity will appear here."
    const val connectingStatus = "Connecting to Google Drive…"
    const val backupInProgressStatus = "Saving backup to Google Drive…"
    const val searchInProgressStatus = "Searching Google Drive for backups…"
    const val restoreInProgressStatus = "Restoring the selected backup…"

    const val backupConfirmationTitle = "Back up to Google Drive?"
    const val backupConfirmationMessage = "This saves your meal and workout plans, workout records, health history (including weight, steps, sleep and calories), and related progress to the private Routinely backup area in your Google account. This is separate from Android device backup and uses your Google Drive storage."
    const val restoreSearchTitle = "Find a Google Drive backup?"
    const val restoreSearchMessage = "Routinely will search the private backup area associated with the Google account you select. Restoring replaces the backed-up plans, records, health history, weight, and related progress stored on this device. Health Connect can sync available data again afterward."
    const val restoreConfirmationTitle = "Restore this backup?"

    const val authorizationIncompleteTitle = "Google Drive access not completed"
    const val authorizationIncompleteMessage = "Google Drive access could not be completed. No backup or restore was performed. Please try again and approve the access request."
    const val authorizationUnavailableMessage = "Routinely could not access Google Drive. Please try again."
    const val backupSuccessTitle = "Backup complete"
    const val restoreSuccessTitle = "Restore complete"
    const val noBackupTitle = "No backup found"
    const val noBackupMessage = "No Routinely backup was found for the selected Google account. Try the account used to create the backup."
    const val backupFailureTitle = "Backup not completed"
    const val searchFailureTitle = "Could not find backups"
    const val restoreFailureTitle = "Restore not completed"

    fun backupSaved(date: String, size: String): String =
        "Your backup was saved to Google Drive on $date ($size)."

    fun backupsFound(count: Int): String =
        "Found $count backup${if (count == 1) "" else "s"}. Select one to restore."

    fun restoreConfirmation(date: String): String =
        "This will replace the meal and workout plans, health history, weight history, and related progress currently stored on this device with the backup from $date. This action cannot be undone unless you back up the current data first. Health Connect can sync available data again afterward."

    const val restoreSuccessMessage =
        "Your selected backup was restored to this device. Health Connect can sync available records again."

    fun operationFailure(operation: DriveBackupOperation, detail: String?): String {
        val normalizedDetail = detail.orEmpty()
        if (normalizedDetail.contains("has not been used", ignoreCase = true) ||
            normalizedDetail.contains("API is disabled", ignoreCase = true) ||
            normalizedDetail.contains("API has not been enabled", ignoreCase = true)
        ) {
            return "Google Drive access is not enabled for this app. Enable the Google Drive API in the app's Google Cloud project, then try again."
        }
        return when (operation) {
            DriveBackupOperation.BACKUP -> "Routinely could not save the backup. Check your connection and try again."
            DriveBackupOperation.SEARCH -> "Routinely could not search Google Drive. Check your connection and try again."
            DriveBackupOperation.RESTORE -> "Routinely could not restore the selected backup. Check your connection and device storage, then try again."
        }
    }
}
