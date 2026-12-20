package com.lebgaa.catchlog.ui.common

import androidx.annotation.StringRes
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.domain.result.FieldError
import com.lebgaa.catchlog.domain.result.ValidationCode
import com.google.android.material.textfield.TextInputLayout

@StringRes
fun ValidationCode.messageRes(): Int = when (this) {
    ValidationCode.REQUIRED -> R.string.validation_required
    ValidationCode.TOO_LONG -> R.string.validation_too_long
    ValidationCode.OUT_OF_RANGE -> R.string.validation_out_of_range
    ValidationCode.INVALID_FORMAT -> R.string.validation_invalid_format
    ValidationCode.DUPLICATE_NAME -> R.string.validation_duplicate_name
    ValidationCode.INVALID_DATE_RANGE -> R.string.validation_invalid_date_range
    ValidationCode.INVALID_INVITE -> R.string.validation_invalid_invite
}

@StringRes
fun FieldError.messageRes(): Int =
    if (field == "confirmPassword" && code == ValidationCode.INVALID_FORMAT) {
        R.string.validation_password_mismatch
    } else {
        code.messageRes()
    }

fun TextInputLayout.showFieldError(error: FieldError?) {
    if (error == null) {
        clearFieldError()
        return
    }
    isErrorEnabled = true
    this.error = context.getString(error.messageRes())
}

fun TextInputLayout.clearFieldError() {
    error = null
    isErrorEnabled = false
}

fun TextInputLayout.clearErrorOnEdit() {
    editText?.addTextChangedListener(
        object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: android.text.Editable?) {
                if (!error.isNullOrEmpty()) clearFieldError()
            }
        },
    )
}
