package com.lebgaa.catchlog.ui.common

import android.content.Context
import androidx.annotation.StringRes
import androidx.appcompat.app.AlertDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * Accessible confirmation dialog convention for destructive or noteworthy actions.
 * Callers pass string resources; the confirm action runs only after explicit acknowledgement.
 */
object ConfirmationDialog {
    fun show(
        context: Context,
        @StringRes titleRes: Int,
        @StringRes messageRes: Int,
        @StringRes confirmRes: Int,
        @StringRes cancelRes: Int = com.lebgaa.catchlog.R.string.action_cancel,
        messageArgs: Array<out Any>? = null,
        onConfirm: () -> Unit,
    ): AlertDialog {
        val message = if (messageArgs == null) {
            context.getString(messageRes)
        } else {
            context.getString(messageRes, *messageArgs)
        }
        return MaterialAlertDialogBuilder(context)
            .setTitle(titleRes)
            .setMessage(message)
            .setNegativeButton(cancelRes, null)
            .setPositiveButton(confirmRes) { _, _ -> onConfirm() }
            .show()
    }
}
