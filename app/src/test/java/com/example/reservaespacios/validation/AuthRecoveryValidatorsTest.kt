package com.example.reservaespacios.validation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthRecoveryValidatorsTest {

    @Test fun six_digit_code_passes() = assertNull(AuthValidators.validateResetCode("123456"))
    @Test fun code_with_spaces_around_is_trimmed() = assertNull(AuthValidators.validateResetCode(" 123456 "))
    @Test fun empty_code_fails() = assertEquals("Ingresa el código que recibiste", AuthValidators.validateResetCode(""))
    @Test fun short_code_fails() = assertNotNull(AuthValidators.validateResetCode("12345"))
    @Test fun long_code_fails() = assertNotNull(AuthValidators.validateResetCode("1234567"))
    @Test fun code_with_letters_fails() = assertNotNull(AuthValidators.validateResetCode("12a456"))

    @Test fun no_password_fields_means_name_only_change() =
        assertFalse(AuthValidators.wantsPasswordChange("", "", ""))

    @Test fun any_password_field_means_password_change() {
        assertTrue(AuthValidators.wantsPasswordChange("Actual123", "", ""))
        assertTrue(AuthValidators.wantsPasswordChange("", "Nueva1234", ""))
        assertTrue(AuthValidators.wantsPasswordChange("", "", "Nueva1234"))
    }

    @Test fun new_password_equal_to_current_fails() =
        assertNotNull(AuthValidators.validateDifferentPassword("Clave1234", "Clave1234"))

    @Test fun different_new_password_passes() =
        assertNull(AuthValidators.validateDifferentPassword("Clave1234", "Clave5678"))

    @Test fun empty_current_password_does_not_trigger_the_difference_error() =
        assertNull(AuthValidators.validateDifferentPassword("", "Clave5678"))
}
