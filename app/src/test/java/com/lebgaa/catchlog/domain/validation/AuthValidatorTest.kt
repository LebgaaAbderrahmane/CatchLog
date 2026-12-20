package com.lebgaa.catchlog.domain.validation

import com.lebgaa.catchlog.domain.model.CaptainRegistrationInput
import com.lebgaa.catchlog.domain.model.OwnerRegistrationInput
import com.lebgaa.catchlog.domain.result.ValidationCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthValidatorTest {

    @Test
    fun loginRejectsBlankMalformedAndShortValues() {
        val errors = AuthValidator.validateLogin("not-an-email", "short")
        assertEquals(ValidationCode.INVALID_FORMAT, errors.first { it.field == "email" }.code)
        assertEquals(ValidationCode.OUT_OF_RANGE, errors.first { it.field == "password" }.code)
        assertTrue(AuthValidator.validateLogin("owner@example.test", "password1").isEmpty())
    }

    @Test
    fun ownerRegistrationValidatesAllBusinessFields() {
        val errors = AuthValidator.validateOwnerRegistration(
            OwnerRegistrationInput(
                fullName = " ",
                email = "bad",
                password = "123",
                businessName = "",
                currencyCode = "dz",
            ),
        ).associateBy { it.field }
        assertEquals(ValidationCode.REQUIRED, errors["fullName"]?.code)
        assertEquals(ValidationCode.INVALID_FORMAT, errors["email"]?.code)
        assertEquals(ValidationCode.OUT_OF_RANGE, errors["password"]?.code)
        assertEquals(ValidationCode.REQUIRED, errors["businessName"]?.code)
        assertEquals(ValidationCode.INVALID_FORMAT, errors["currencyCode"]?.code)

        assertTrue(
            AuthValidator.validateOwnerRegistration(
                OwnerRegistrationInput(
                    fullName = "Owner One",
                    email = "owner@example.test",
                    password = "password1",
                    businessName = "Business One",
                    currencyCode = "DZD",
                ),
            ).isEmpty(),
        )
    }

    @Test
    fun captainRegistrationRequiresInviteCode() {
        val errors = AuthValidator.validateCaptainRegistration(
            CaptainRegistrationInput(
                fullName = "Captain One",
                email = "captain@example.test",
                password = "password1",
                inviteCode = " ",
            ),
        )
        assertEquals(listOf("inviteCode"), errors.map { it.field })
        assertEquals(ValidationCode.REQUIRED, errors.single().code)
    }
}
