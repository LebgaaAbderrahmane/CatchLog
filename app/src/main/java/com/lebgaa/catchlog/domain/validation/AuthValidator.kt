package com.lebgaa.catchlog.domain.validation

import com.lebgaa.catchlog.domain.model.CaptainRegistrationInput
import com.lebgaa.catchlog.domain.model.OwnerRegistrationInput
import com.lebgaa.catchlog.domain.model.ProfileUpdateInput
import com.lebgaa.catchlog.domain.result.FieldError
import com.lebgaa.catchlog.domain.result.ValidationCode

/**
 * Pure validation for identity inputs at the auth/UI/repository boundary.
 * Field names match the canonical input properties in docs/16_MVP_CONTRACT.md.
 */
object AuthValidator {
    const val FULL_NAME_MAX = 80
    const val BUSINESS_NAME_MAX = 100
    const val EMAIL_MAX = 254
    const val PASSWORD_MIN = 8
    const val PASSWORD_MAX = 72
    const val PHONE_MAX = 32
    const val INVITE_CODE_MAX = 64

    private val emailPattern = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
    private val currencyPattern = Regex("^[A-Z]{3}$")

    fun validateLogin(email: String, password: String): List<FieldError> {
        val errors = mutableListOf<FieldError>()
        validateEmail(email, errors)
        when {
            password.isEmpty() -> errors += FieldError("password", ValidationCode.REQUIRED)
            password.length !in PASSWORD_MIN..PASSWORD_MAX ->
                errors += FieldError("password", ValidationCode.OUT_OF_RANGE)
        }
        return errors
    }

    fun validateOwnerRegistration(input: OwnerRegistrationInput): List<FieldError> {
        val errors = mutableListOf<FieldError>()
        validateFullName(input.fullName, errors)
        validateEmail(input.email, errors)
        validateNewPassword(input.password, errors)
        val businessName = input.businessName.trim()
        when {
            businessName.isEmpty() -> errors += FieldError("businessName", ValidationCode.REQUIRED)
            businessName.length > BUSINESS_NAME_MAX -> errors += FieldError("businessName", ValidationCode.TOO_LONG)
        }
        val currency = input.currencyCode.trim().uppercase()
        if (!currencyPattern.matches(currency)) {
            errors += FieldError("currencyCode", ValidationCode.INVALID_FORMAT)
        }
        return errors
    }

    fun validateCaptainRegistration(input: CaptainRegistrationInput): List<FieldError> {
        val errors = mutableListOf<FieldError>()
        validateFullName(input.fullName, errors)
        validateEmail(input.email, errors)
        validateNewPassword(input.password, errors)
        val invite = input.inviteCode.trim()
        when {
            invite.isEmpty() -> errors += FieldError("inviteCode", ValidationCode.REQUIRED)
            invite.length > INVITE_CODE_MAX -> errors += FieldError("inviteCode", ValidationCode.TOO_LONG)
        }
        return errors
    }

    fun validateProfileUpdate(input: ProfileUpdateInput): List<FieldError> {
        val errors = mutableListOf<FieldError>()
        validateFullName(input.fullName, errors)
        val phone = input.phone?.trim().orEmpty()
        if (phone.isNotEmpty() && phone.length > PHONE_MAX) {
            errors += FieldError("phone", ValidationCode.TOO_LONG)
        }
        return errors
    }

    fun validatePasswordChange(currentPassword: String, newPassword: String): List<FieldError> {
        val errors = mutableListOf<FieldError>()
        if (currentPassword.isEmpty()) {
            errors += FieldError("currentPassword", ValidationCode.REQUIRED)
        }
        validateNewPassword(newPassword, errors, fieldName = "newPassword")
        return errors
    }

    private fun validateFullName(fullName: String, errors: MutableList<FieldError>) {
        val trimmed = fullName.trim()
        when {
            trimmed.isEmpty() -> errors += FieldError("fullName", ValidationCode.REQUIRED)
            trimmed.length > FULL_NAME_MAX -> errors += FieldError("fullName", ValidationCode.TOO_LONG)
        }
    }

    private fun validateEmail(email: String, errors: MutableList<FieldError>) {
        val trimmed = email.trim()
        when {
            trimmed.isEmpty() -> errors += FieldError("email", ValidationCode.REQUIRED)
            trimmed.length > EMAIL_MAX || !emailPattern.matches(trimmed) ->
                errors += FieldError("email", ValidationCode.INVALID_FORMAT)
        }
    }

    private fun validateNewPassword(
        password: String,
        errors: MutableList<FieldError>,
        fieldName: String = "password",
    ) {
        when {
            password.isEmpty() -> errors += FieldError(fieldName, ValidationCode.REQUIRED)
            password.length !in PASSWORD_MIN..PASSWORD_MAX ->
                errors += FieldError(fieldName, ValidationCode.OUT_OF_RANGE)
        }
    }
}
