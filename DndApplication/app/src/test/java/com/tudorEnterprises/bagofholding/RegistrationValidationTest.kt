package com.tudorEnterprises.bagofholding

import com.tudorEnterprises.bagofholding.objects.RegistrationValidation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class RegistrationValidationTest {
    private fun problem(username: String, email: String = "a@example.test", password: String = "pw", confirm: String = password) =
        RegistrationValidation.problem(username, email, password, confirm)

    @Test
    fun blankUsernamesAreRefused() {
        listOf("", " ", "    ", "\t", "\n ").forEach { assertEquals("Choose a username.", problem(it)) }
    }

    @Test
    fun usernameLengthIsLimited() {
        assertNotNull(problem("ab"))
        assertNotNull(problem("a".repeat(33)))
        assertNull(problem("abc"))
        assertNull(problem("a".repeat(32)))
    }

    @Test
    fun onlySafeCharactersAreAllowed() {
        assertNotNull(problem("two words"))
        assertNotNull(problem("аlex")) // Cyrillic a
        assertNotNull(problem("me@home"))
        assertNull(problem("Ok_name.1-x"))
    }

    @Test
    fun surroundingSpacesAreTrimmed() {
        assertNull(problem("  alex  "))
        assertEquals("alex", RegistrationValidation.normalizeUsername("  alex \t"))
        assertNotNull(problem("  ab  "))
    }

    @Test
    fun emailAndPasswordMustBeFilledIn() {
        assertEquals("Enter your email address.", problem("alex", email = "  "))
        assertEquals("Choose a password.", problem("alex", password = "   "))
        assertEquals("Passwords do not match", problem("alex", password = "pw1", confirm = "pw2"))
    }
}
